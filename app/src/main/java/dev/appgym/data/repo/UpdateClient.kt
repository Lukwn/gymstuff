package dev.appgym.data.repo

import dev.appgym.domain.compareVersions
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Última versión publicada. [sha256] en hexadecimal, si GitHub lo da. */
data class Release(val version: String, val notes: String, val url: String, val size: Long, val sha256: String?)

@Serializable
private data class GithubRelease(
    @SerialName("tag_name") val tag: String,
    val body: String? = null,
    val assets: List<GithubAsset> = emptyList(),
)

@Serializable
private data class GithubAsset(
    val name: String,
    val state: String,
    val size: Long,
    val digest: String? = null,
    @SerialName("browser_download_url") val url: String,
)

private const val TIMEOUT_MILLIS = 15_000
private const val OFFLINE = "No hay conexión. Comprueba la red y vuelve a intentarlo."
private const val UNREADABLE = "GitHub ha respondido algo que no se entiende. Inténtalo más tarde."
private const val INCOMPLETE = "La descarga se ha quedado a medias. Comprueba la red y vuelve a intentarlo."
private const val DAMAGED = "El fichero descargado está dañado. Vuelve a intentarlo."
private const val NO_SPACE = "No hay espacio libre suficiente para descargar la actualización."
private const val NOT_SAVED = "No se pudo guardar la descarga. Comprueba el espacio libre."

/** Consulta y descarga las releases de GitHub. Sin Android. */
class UpdateClient(
    private val latestUrl: String = "https://api.github.com/repos/Lukwn/gymstuff/releases/latest",
    private val downloadPrefix: String = "https://github.com/Lukwn/gymstuff/releases/download/",
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun latest(): Release = withContext(Dispatchers.IO) {
        val text = try {
            val connection = open(latestUrl)
            try {
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                check(connection)
                connection.inputStream.use { it.readBytes().decodeToString() }
            } finally {
                connection.disconnect()
            }
        } catch (e: IOException) {
            coroutineContext.ensureActive()
            throw UserError(OFFLINE, e)
        }
        parse(text)
    }

    /** Deja en [target] el fichero entero y comprobado, o nada. */
    suspend fun download(release: Release, target: File, onProgress: (Long) -> Unit): Unit = withContext(Dispatchers.IO) {
        val folder = target.absoluteFile.parentFile!!
        folder.mkdirs()
        if (folder.usableSpace < release.size) throw UserError(NO_SPACE)
        val partial = saving { File.createTempFile("gymstuff-", ".part", folder) }
        try {
            val connection = try {
                open(release.url).also {
                    // Sin compresión: el tamaño se compara byte a byte.
                    it.setRequestProperty("Accept-Encoding", "identity")
                    check(it)
                }
            } catch (e: IOException) {
                coroutineContext.ensureActive()
                throw UserError(OFFLINE, e)
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            try {
                val input = receiving { connection.inputStream }
                input.use {
                    saving { partial.outputStream() }.use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val n = receiving { input.read(buffer) }
                            if (n < 0) break
                            total += n
                            if (total > release.size) throw UserError(DAMAGED)
                            saving { out.write(buffer, 0, n) }
                            digest.update(buffer, 0, n)
                            onProgress(total)
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            ensureActive()
            if (total < release.size) throw UserError(INCOMPLETE)
            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            if (release.sha256 != null && !release.sha256.equals(sha256, ignoreCase = true)) throw UserError(DAMAGED)
            target.delete()
            if (!partial.renameTo(target)) throw UserError(NOT_SAVED)
        } finally {
            partial.delete()
        }
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = TIMEOUT_MILLIS
        readTimeout = TIMEOUT_MILLIS
        // El de serie incluye el modelo del móvil.
        setRequestProperty("User-Agent", "gymstuff")
    }

    private fun check(connection: HttpURLConnection) {
        val message = when (val code = connection.responseCode) {
            200 -> return
            403, 429 -> "GitHub ha limitado las consultas desde tu red. Prueba más tarde."
            404 -> "No hay versiones publicadas."
            else -> "GitHub no ha respondido bien (error $code). Inténtalo más tarde."
        }
        connection.disconnect()
        throw UserError(message)
    }

    private fun parse(text: String): Release {
        val release = try {
            json.decodeFromString<GithubRelease>(text)
        } catch (e: IllegalArgumentException) {
            throw UserError(UNREADABLE, e)
        }
        val version = release.tag.removePrefix("v")
        if (compareVersions(version, version) == null) throw UserError(UNREADABLE)
        val asset = release.assets.firstOrNull {
            it.name == "gymstuff-$version.apk" && it.state == "uploaded" && it.size > 0 && it.url.startsWith(downloadPrefix)
        } ?: throw UserError("La última versión publicada no trae el fichero para instalar. Inténtalo más tarde.")
        val sha256 = asset.digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
        return Release(version, release.body.orEmpty(), asset.url, asset.size, sha256)
    }

    private inline fun <T> saving(block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw UserError(NOT_SAVED, e)
    }

    private suspend inline fun <T> receiving(block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        coroutineContext.ensureActive()
        throw UserError(INCOMPLETE, e)
    }
}
