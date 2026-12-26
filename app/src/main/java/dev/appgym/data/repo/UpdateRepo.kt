package dev.appgym.data.repo

import android.content.Intent
import android.content.pm.PackageInfo
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import dev.appgym.App
import dev.appgym.BuildConfig
import dev.appgym.domain.isNewerVersion
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** APK ya descargado y comprobado. */
data class Downloaded(val version: String, val file: File)

/** Actualizar la app desde GitHub: descarga, comprobación del APK e instalador del sistema. */
class UpdateRepo(private val app: App) {
    private val client = UpdateClient()

    // En la caché: no entra en ninguna copia y el sistema puede vaciarla.
    private val folder: File get() = File(app.cacheDir, "update")

    suspend fun latest(): Release = client.latest()

    fun isNewer(release: Release): Boolean = isNewerVersion(release.version, BuildConfig.VERSION_NAME)

    suspend fun download(release: Release, onProgress: (Long) -> Unit): File = withContext(Dispatchers.IO) {
        folder.listFiles().orEmpty().forEach { it.delete() }
        val file = File(folder, "$PREFIX${release.version}$SUFFIX")
        client.download(release, file, onProgress)
        if (!isUpdate(file, release.version)) {
            file.delete()
            throw UserError("El fichero descargado no es una actualización de gymstuff.")
        }
        file
    }

    /** Lo que quedó descargado si aún sirve. Borra el resto: temporales y versiones ya instaladas. */
    suspend fun pending(): Downloaded? = withContext(Dispatchers.IO) {
        var found: Downloaded? = null
        folder.listFiles().orEmpty().forEach { file ->
            val version = file.name.removePrefix(PREFIX).removeSuffix(SUFFIX)
            if (found == null && file.name == "$PREFIX$version$SUFFIX" && isUpdate(file, version)) {
                found = Downloaded(version, file)
            } else {
                file.delete()
            }
        }
        found
    }

    fun canInstall(): Boolean = app.packageManager.canRequestPackageInstalls()

    fun installIntent(file: File): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(FileProvider.getUriForFile(app, "${app.packageName}.files", file), "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    fun permissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", app.packageName, null))

    /** La firma no se mira aquí: Android ya se niega a instalar encima un APK firmado con otra clave. */
    @Suppress("DEPRECATION")
    private fun isUpdate(file: File, version: String): Boolean {
        val archive: PackageInfo = app.packageManager.getPackageArchiveInfo(file.path, 0) ?: return false
        val installed = app.packageManager.getPackageInfo(app.packageName, 0)
        return archive.packageName == app.packageName &&
            archive.versionName == version &&
            PackageInfoCompat.getLongVersionCode(archive) > PackageInfoCompat.getLongVersionCode(installed)
    }

    private companion object {
        const val PREFIX = "gymstuff-"
        const val SUFFIX = ".apk"
    }
}
