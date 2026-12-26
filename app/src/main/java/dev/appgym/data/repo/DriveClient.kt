package dev.appgym.data.repo

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Qué ha fallado con Drive, qué decirle al usuario y si tiene sentido reintentar solo. */
enum class DriveError(val message: String, val retry: Boolean) {
    OFFLINE("No hay conexión. Comprueba la red y vuelve a intentarlo.", true),
    PERMISSION("gymstuff ya no tiene permiso para tu Drive. Vuelve a conectarlo.", false),
    UNREGISTERED("Esta versión de gymstuff no está registrada en Google, así que no puede usar Drive.", false),
    NO_PLAY_SERVICES("Este móvil no tiene los servicios de Google actualizados. Actualízalos para usar Drive.", false),
    FULL("No queda espacio en tu Google Drive.", false),
    BUSY("Google Drive está ocupado. Inténtalo más tarde.", true),
    CANCELED("Has cancelado la conexión con Google Drive.", false),
    OTHER("No se pudo completar la operación con Google Drive. Inténtalo más tarde.", true),
}

/** [unauthorized]: el token no vale y con otro puede que sí. */
class DriveException(val error: DriveError, cause: Throwable? = null, val unauthorized: Boolean = false) :
    UserError(error.message, cause)

@Serializable
data class DriveFile(
    val id: String,
    val name: String = "",
    /** Drive manda el tamaño como texto. */
    @SerialName("size") val sizeText: String? = null,
    val createdTime: String = "",
    val appProperties: Map<String, String> = emptyMap(),
) {
    val size: Long get() = sizeText?.toLongOrNull() ?: 0
}

@Serializable
private data class DriveList(val files: List<DriveFile> = emptyList(), val nextPageToken: String? = null)

private const val CONNECT_TIMEOUT = 15_000
private const val READ_TIMEOUT = 60_000
private const val FOLDER_MIME = "application/vnd.google-apps.folder"
private const val JSON_MIME = "application/json; charset=UTF-8"

/** Lo justo de la API REST de Drive. Sin Android. */
class DriveClient(
    private val api: String = "https://www.googleapis.com/drive/v3",
    private val uploads: String = "https://www.googleapis.com/upload/drive/v3",
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun account(token: String): String? {
        val text = call("$api/about?fields=${encode("user(emailAddress)")}", token) { it.text() }
        return parse { json.parseToJsonElement(text).jsonObject["user"]?.jsonObject?.get("emailAddress")?.jsonPrimitive?.content }
    }

    /** La carpeta más antigua con ese nombre, o null. */
    suspend fun findFolder(token: String, name: String, parent: String? = null): String? {
        var query = "mimeType='$FOLDER_MIME' and name='${escape(name)}' and trashed=false"
        if (parent != null) query += " and '${escape(parent)}' in parents"
        return query(token, query, "createdTime").firstOrNull()?.id
    }

    suspend fun folder(token: String, name: String, parent: String? = null): String {
        findFolder(token, name, parent)?.let { return it }
        val metadata = buildJsonObject {
            put("name", name)
            put("mimeType", FOLDER_MIME)
            if (parent != null) put("parents", JsonArray(listOf(JsonPrimitive(parent))))
        }
        val text = call("$api/files?fields=id", token, "POST", { it.send(metadata) }) { it.text() }
        return parse { json.decodeFromString<DriveFile>(text).id }
    }

    suspend fun list(token: String, folder: String): List<DriveFile> =
        query(token, "'${escape(folder)}' in parents and trashed=false", "createdTime desc")

    private suspend fun query(token: String, query: String, order: String): List<DriveFile> {
        val files = mutableListOf<DriveFile>()
        var page: String? = null
        do {
            coroutineContext.ensureActive()
            var url = "$api/files?q=${encode(query)}&orderBy=${encode(order)}&pageSize=1000" +
                "&fields=${encode("nextPageToken,files(id,name,size,createdTime,appProperties)")}"
            page?.let { url += "&pageToken=${encode(it)}" }
            val text = call(url, token) { it.text() }
            val result = parse { json.decodeFromString<DriveList>(text) }
            files += result.files
            page = result.nextPageToken
        } while (page != null)
        return files
    }

    /** Subida reanudable en una sola petición; si se corta, se empieza de nuevo. */
    suspend fun upload(
        token: String,
        file: File,
        name: String,
        mime: String,
        folder: String,
        appProperties: Map<String, String> = emptyMap(),
    ) {
        val length = file.length()
        val metadata = buildJsonObject {
            put("name", name)
            put("parents", JsonArray(listOf(JsonPrimitive(folder))))
            if (appProperties.isNotEmpty()) put("appProperties", JsonObject(appProperties.mapValues { JsonPrimitive(it.value) }))
        }
        val session = call(
            "$uploads/files?uploadType=resumable&fields=id",
            token,
            "POST",
            {
                it.setRequestProperty("X-Upload-Content-Type", mime)
                it.setRequestProperty("X-Upload-Content-Length", length.toString())
                it.send(metadata)
            },
        ) { it.getHeaderField("Location") ?: throw DriveException(DriveError.OTHER) }
        val input = local { file.inputStream() }
        input.use {
            call(
                session,
                token,
                "PUT",
                { connection ->
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", mime)
                    connection.setFixedLengthStreamingMode(length)
                    connection.outputStream.use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = local { input.read(buffer) }
                            if (n < 0) break
                            out.write(buffer, 0, n)
                        }
                    }
                },
            ) { it.text() }
        }
    }

    /** Deja en [target] el fichero entero, o nada. */
    suspend fun download(token: String, id: String, target: File) {
        val partial = File(target.path + ".part")
        try {
            call("$api/files/${encode(id)}?alt=media", token) { connection ->
                // Sin compresión: así un corte se nota por el tamaño.
                val expected = connection.contentLengthLong
                connection.inputStream.use { input ->
                    local { partial.outputStream() }.use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            total += n
                            local { out.write(buffer, 0, n) }
                        }
                        if (expected >= 0 && total < expected) throw DriveException(DriveError.OFFLINE)
                    }
                }
            }
            target.delete()
            if (!partial.renameTo(target)) throw DriveException(DriveError.OTHER)
        } finally {
            partial.delete()
        }
    }

    suspend fun trash(token: String, id: String) {
        call(
            "$api/files/${encode(id)}?fields=id",
            token,
            "POST",
            {
                // HttpURLConnection no admite PATCH en la JVM.
                it.setRequestProperty("X-HTTP-Method-Override", "PATCH")
                it.send(buildJsonObject { put("trashed", true) })
            },
        ) { it.text() }
    }

    private suspend fun <T> call(
        url: String,
        token: String,
        method: String = "GET",
        prepare: suspend (HttpURLConnection) -> Unit = {},
        read: suspend (HttpURLConnection) -> T,
    ): T = withContext(Dispatchers.IO) {
        try {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.connectTimeout = CONNECT_TIMEOUT
                connection.readTimeout = READ_TIMEOUT
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.setRequestProperty("User-Agent", "gymstuff")
                connection.setRequestProperty("Accept-Encoding", "identity")
                prepare(connection)
                val status = connection.responseCode
                if (status !in 200..299) {
                    val body = connection.errorStream?.use { it.readBytes().decodeToString() }.orEmpty()
                    throw DriveException(driveError(status, body), unauthorized = status == 401)
                }
                read(connection)
            } finally {
                connection.disconnect()
            }
        } catch (e: IOException) {
            coroutineContext.ensureActive()
            throw DriveException(DriveError.OFFLINE, e)
        }
    }

    private fun HttpURLConnection.send(body: JsonObject) {
        val bytes = body.toString().toByteArray()
        doOutput = true
        setRequestProperty("Content-Type", JSON_MIME)
        setFixedLengthStreamingMode(bytes.size)
        outputStream.use { it.write(bytes) }
    }

    private fun HttpURLConnection.text(): String = inputStream.use { it.readBytes().decodeToString() }

    /** Un fallo con un fichero del móvil no es falta de conexión. */
    private inline fun <T> local(block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw DriveException(DriveError.OTHER, e)
    }

    private inline fun <T> parse(block: () -> T): T = try {
        block()
    } catch (e: IllegalArgumentException) {
        throw DriveException(DriveError.OTHER, e)
    }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")

    private fun escape(value: String) = value.replace("\\", "\\\\").replace("'", "\\'")
}

internal fun driveError(status: Int, body: String): DriveError = when (status) {
    401 -> DriveError.PERMISSION
    403 -> when (errorReason(body)) {
        "storageQuotaExceeded" -> DriveError.FULL
        "rateLimitExceeded", "userRateLimitExceeded" -> DriveError.BUSY
        "accessNotConfigured" -> DriveError.UNREGISTERED
        "insufficientPermissions", "insufficientFilePermissions", "appNotAuthorizedToFile" -> DriveError.PERMISSION
        else -> DriveError.OTHER
    }
    429, in 500..599 -> DriveError.BUSY
    else -> DriveError.OTHER
}

private fun errorReason(body: String): String? = runCatching {
    Json.parseToJsonElement(body).jsonObject.getValue("error").jsonObject.getValue("errors")
        .jsonArray.first().jsonObject.getValue("reason").jsonPrimitive.content
}.getOrNull()
