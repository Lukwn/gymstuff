package dev.appgym.data.repo

import android.content.Context
import android.content.Intent
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Build
import android.util.Log
import dev.appgym.App
import dev.appgym.data.db.AppDatabase
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Fallo con un mensaje que se puede enseñar tal cual. */
open class UserError(message: String, cause: Throwable? = null) : Exception(message, cause)

data class Backup(val file: File, val date: Long, val size: Long) {
    val isAuto: Boolean get() = file.name.startsWith(BackupRepo.AUTO)
}

/** Copias de seguridad en el móvil: un ZIP con la base de datos y las fotos. */
class BackupRepo(private val app: App) {
    private val mutex = Mutex()
    private val directory: File
        get() = (app.getExternalFilesDir("backups") ?: File(app.filesDir, "backups")).apply { mkdirs() }
    private val photos: File get() = File(app.filesDir, PHOTOS)

    /** Copia automática tras un entreno, si está activada en Ajustes. */
    suspend fun auto() {
        try {
            if (!app.settings.get().autoBackup) return
            create(AUTO)
            prune(AUTO, KEEP_AUTO)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("BackupRepo", "No se pudo crear la copia automática", e)
        }
    }

    suspend fun list(): List<Backup> = withContext(Dispatchers.IO) {
        directory.listFiles { f -> f.isFile && f.name.endsWith(".zip") }.orEmpty()
            .map { Backup(it, it.lastModified(), it.length()) }
            .sortedByDescending { it.date }
    }

    suspend fun delete(backup: Backup): Unit = withContext(Dispatchers.IO) {
        if (!backup.file.delete()) throw UserError("No se pudo borrar la copia.")
    }

    suspend fun create(prefix: String = ""): File = withContext(Dispatchers.IO) {
        mutex.withLock { createLocked(prefix) }
    }

    /** Escribe una copia nueva en el fichero elegido por el usuario. */
    suspend fun saveTo(uri: Uri): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val out = app.contentResolver.openOutputStream(uri, "wt") ?: throw UserError("No se puede escribir en ese fichero.")
            out.use { write(it) }
        }
    }

    /** Deja una copia de [file] en la carpeta que puede compartir el FileProvider. */
    suspend fun shareable(file: File): File = withContext(Dispatchers.IO) {
        file.copyTo(File(shareDirectory(app), file.name), overwrite = true)
    }

    /** Fotos de progreso y de ejercicios. Tienen nombre único y no cambian una vez escritas. */
    fun photoFiles(): List<File> = photos.listFiles { f -> f.isFile && f.name != ILLUSTRATION_PICKS }.orEmpty().toList()

    /** Copia sin fotos, solo con su lista, para Drive. Devuelve las que hay que tener allí aparte. */
    suspend fun createForDrive(target: File): List<File> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val others = photoFiles()
            val manifest = File.createTempFile("fotos", ".json", app.cacheDir)
            try {
                manifest.writeText(encodeManifest(others.map { PhotoRef(it.name, it.length()) }))
                val picks = File(photos, ILLUSTRATION_PICKS)
                target.outputStream().use { out ->
                    write(out) {
                        if (picks.isFile) add("$PHOTOS/$ILLUSTRATION_PICKS", picks)
                        add(PHOTO_MANIFEST, manifest)
                    }
                }
            } finally {
                manifest.delete()
            }
            others
        }
    }

    /** Las fotos que una copia de Drive espera encontrar fuera de ella. */
    suspend fun photosIn(zip: File): List<PhotoRef> = withContext(Dispatchers.IO) { readManifest(zip) }

    /**
     * Sustituye todos los datos. Si devuelve, la base queda cerrada y hay que reiniciar la app con [restart];
     * false = no se pudo sustituir y siguen los datos anteriores. Si lanza, no se ha tocado nada.
     */
    suspend fun restore(file: File, photosFrom: File? = null): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock { file.inputStream().use { restoreLocked(it, photosFrom) } }
    }

    suspend fun restore(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val input = app.contentResolver.openInputStream(uri) ?: throw UserError("No se puede leer ese fichero.")
            input.use { restoreLocked(it) }
        }
    }

    private fun createLocked(prefix: String): File {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        var target = File(directory, "${prefix}gymstuff-$stamp.zip")
        var n = 2
        while (target.exists()) target = File(directory, "${prefix}gymstuff-$stamp-${n++}.zip")
        val partial = File(directory, target.name + ".tmp")
        try {
            partial.outputStream().use { write(it) }
            if (!partial.renameTo(target)) throw UserError("No se pudo guardar la copia.")
        } finally {
            partial.delete()
        }
        return target
    }

    private fun write(
        out: OutputStream,
        rest: ZipOutputStream.() -> Unit = { photos.listFiles { f -> f.isFile }.orEmpty().forEach { add("$PHOTOS/${it.name}", it) } },
    ) {
        val snapshot = File.createTempFile("snapshot", ".db", app.cacheDir)
        try {
            copyDatabase(snapshot)
            ZipOutputStream(out.buffered()).use { zip ->
                zip.add(AppDatabase.NAME, snapshot)
                zip.rest()
            }
        } finally {
            snapshot.delete()
        }
    }

    private fun ZipOutputStream.add(name: String, file: File) {
        putNextEntry(ZipEntry(name))
        file.inputStream().use { it.copyTo(this) }
        closeEntry()
    }

    /**
     * Copia coherente de la base abierta. `VACUUM INTO` la hace el propio SQLite; copiar el fichero a mano suelta
     * al cerrarlo los bloqueos de este proceso (https://www.sqlite.org/howtocorrupt.html, 2.2), así que solo se usa
     * en Android 10 y anteriores, donde no existe la orden y ningún otro proceso abre la base.
     */
    private fun copyDatabase(target: File) {
        val db = app.db.openHelper.writableDatabase
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            db.execSQL("VACUUM INTO ?", arrayOf<Any>(target.path))
            return
        }
        val source = app.getDatabasePath(AppDatabase.NAME)
        val wal = File(source.path + "-wal")
        repeat(20) {
            db.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            db.beginTransaction()
            try {
                if (wal.length() == 0L) {
                    source.copyTo(target, overwrite = true)
                    return
                }
            } finally {
                db.endTransaction()
            }
            Thread.sleep(50)
        }
        throw UserError("La base de datos está ocupada. Inténtalo de nuevo.")
    }

    private fun prune(prefix: String, keep: Int) {
        directory.listFiles { f -> f.name.startsWith(prefix) && f.name.endsWith(".zip") }.orEmpty()
            .sortedByDescending { it.lastModified() }
            .drop(keep)
            .forEach { it.delete() }
    }

    private fun restoreLocked(input: InputStream, photosFrom: File? = null): Boolean {
        val staging = File(app.filesDir, "restore")
        staging.deleteRecursively()
        if (!staging.mkdirs()) throw UserError("No hay espacio para preparar la restauración.")
        try {
            val archive = File(staging, "copia.zip")
            archive.outputStream().use { input.copyLimited(it, MAX_BYTES) }
            val newPhotos = File(staging, PHOTOS).apply { mkdirs() }
            val newDb = File(staging, AppDatabase.NAME)
            val manifest = File(staging, PHOTO_MANIFEST)
            unpack(archive, newDb, newPhotos, manifest)
            validate(newDb)
            // Las copias de Drive no llevan las fotos: se recuperan de lo descargado o de las que ya hay.
            if (manifest.isFile) fillPhotos(parseManifest(manifest.readText()), newPhotos, photosFrom, photos)

            createLocked(PREVIOUS)
            prune(PREVIOUS, KEEP_PREVIOUS)
            return swap(newDb, newPhotos, staging)
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun unpack(archive: File, db: File, photosDir: File, manifest: File) {
        try {
            ZipFile(archive).use { zip ->
                var remaining = MAX_BYTES
                for (entry in zip.entries()) {
                    val name = entry.name
                    if (name.startsWith("/") || name.contains('\\') || name.split('/').any { it == ".." }) {
                        throw UserError("La copia contiene rutas no válidas.")
                    }
                    if (entry.isDirectory) continue
                    val photo = name.removePrefix("$PHOTOS/")
                    val target = when {
                        name == AppDatabase.NAME -> db
                        name == PHOTO_MANIFEST -> manifest
                        name.startsWith("$PHOTOS/") && photo.isNotEmpty() && '/' !in photo && photo != "." -> File(photosDir, photo)
                        else -> continue
                    }
                    zip.getInputStream(entry).use { input ->
                        target.outputStream().use { remaining -= input.copyLimited(it, remaining) }
                    }
                }
            }
        } catch (e: UserError) {
            throw e
        } catch (e: Exception) {
            throw UserError("El fichero no es una copia válida o está dañado.", e)
        }
        if (!db.isFile) throw UserError("El fichero no es una copia de gymstuff: falta la base de datos.")
    }

    /** Comprueba la base extraída y ajusta las rutas de las fotos a este móvil. */
    private fun validate(file: File) {
        if (!hasSqliteHeader(file)) throw UserError("La base de datos de la copia no es válida.")
        val identity = app.db.openHelper.writableDatabase.query(IDENTITY).use { if (it.moveToFirst()) it.getString(0) else null }
        try {
            // El gestor por defecto borra los ficheros dañados; aquí basta con rechazarlos.
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE, DatabaseErrorHandler { }).use { db ->
                val ok = db.rawQuery("PRAGMA integrity_check", null).use { it.moveToFirst() && it.getString(0) == "ok" }
                if (!ok) throw UserError("La base de datos de la copia está dañada.")
                if (db.version > AppDatabase.VERSION) throw UserError("La copia es de una versión más nueva de la app. Actualízala primero.")
                val theirs = db.rawQuery(IDENTITY, null).use { if (it.moveToFirst()) it.getString(0) else null }
                if (db.version < 1 || theirs == null || (db.version == AppDatabase.VERSION && theirs != identity)) {
                    throw UserError("La base de datos no es de gymstuff.")
                }
                relocatePhotos(db)
            }
        } catch (e: UserError) {
            throw e
        } catch (e: Exception) {
            throw UserError("La base de datos de la copia no se puede abrir.", e)
        }
    }

    private fun relocatePhotos(db: SQLiteDatabase) {
        val paths = db.rawQuery("SELECT id, photoPath FROM exercise WHERE photoPath IS NOT NULL", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0) to c.getString(1)) }
        }
        paths.forEach { (id, path) ->
            db.execSQL("UPDATE exercise SET photoPath = ? WHERE id = ?", arrayOf<Any>(File(photos, File(path).name).path, id))
        }
    }

    private fun swap(newDb: File, newPhotos: File, staging: File): Boolean {
        val target = app.getDatabasePath(AppDatabase.NAME)
        val oldDb = File(staging, "anterior.db")
        val oldPhotos = File(staging, "fotos-anteriores")
        app.restTimer.stop()
        // Las notificaciones observan la base: leerla ya cerrada tumbaría la app a mitad de la sustitución.
        runBlocking {
            app.notifier.stop()
            app.weekNotifier.stop()
        }
        app.db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        app.db.close()
        // Desde aquí la base está cerrada: pase lo que pase hay que reiniciar.
        var replaced = false
        try {
            move(target, oldDb)
            SIDE_FILES.forEach { File(target.path + it).delete() }
            if (photos.exists()) move(photos, oldPhotos)
            move(newPhotos, photos)
            move(newDb, target)
            replaced = true
        } catch (e: Exception) {
            Log.e("BackupRepo", "Fallo al sustituir los datos; se recuperan los anteriores", e)
            if (oldDb.exists()) {
                target.delete()
                oldDb.renameTo(target)
            }
            if (oldPhotos.exists()) {
                photos.deleteRecursively()
                oldPhotos.renameTo(photos)
            }
        }
        // El catálogo de la copia puede ser de otra versión: que se vuelva a volcar.
        app.getSharedPreferences("catalog", Context.MODE_PRIVATE).edit().clear().commit()
        return replaced
    }

    private fun move(from: File, to: File) {
        if (!from.renameTo(to)) throw UserError("No se pudo mover ${from.name}.")
    }

    companion object {
        const val AUTO = "auto-"
        private const val PREVIOUS = "previa-"
        private const val PHOTOS = "photos"
        private const val KEEP_AUTO = 5
        private const val KEEP_PREVIOUS = 3
        private const val MAX_BYTES = 2L * 1024 * 1024 * 1024
        private const val IDENTITY = "SELECT identity_hash FROM room_master_table"
        private val SIDE_FILES = listOf("-wal", "-shm", "-journal")

        fun shareDirectory(context: Context): File = File(context.cacheDir, "share").apply { mkdirs() }

        /** Cierra el proceso y vuelve a abrir la app. */
        fun restart(context: Context) {
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)?.component
            if (launch != null) context.startActivity(Intent.makeRestartActivityTask(launch))
            Runtime.getRuntime().exit(0)
        }
    }
}

internal fun hasSqliteHeader(file: File): Boolean {
    val expected = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
    val header = ByteArray(expected.size)
    val read = file.inputStream().use { it.read(header) }
    return read == expected.size && header.contentEquals(expected)
}

/** Copia como mucho [limit] bytes; devuelve los copiados. */
internal fun InputStream.copyLimited(out: OutputStream, limit: Long, onChunk: () -> Unit = {}): Long {
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val n = read(buffer)
        if (n < 0) return total
        total += n
        if (total > limit) throw UserError("El fichero es demasiado grande.")
        out.write(buffer, 0, n)
        onChunk()
    }
}
