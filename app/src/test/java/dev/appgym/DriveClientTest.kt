package dev.appgym

import dev.appgym.data.repo.DriveClient
import dev.appgym.data.repo.DriveError
import dev.appgym.data.repo.DriveException
import java.io.File
import java.io.InputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DriveClientTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class Request(val line: String, val headers: Map<String, String>, val body: ByteArray) {
        val method get() = line.split(' ')[0]
        val path get() = URLDecoder.decode(line.split(' ')[1], "UTF-8")
        val text get() = body.decodeToString()
    }

    private class Reply(
        val status: String = "200 OK",
        val body: ByteArray = ByteArray(0),
        val headers: String = "",
        val length: Int = body.size,
    )

    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val base = "http://127.0.0.1:${server.localPort}"

    /** Respuestas en el orden en que llegan las peticiones. */
    private val replies = CopyOnWriteArrayList<Reply>()
    private val requests = CopyOnWriteArrayList<Request>()
    private val client = DriveClient("$base/drive", "$base/upload")

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                try {
                    server.accept().use { socket ->
                        val input = socket.getInputStream()
                        val head = generateSequence { input.line() }.takeWhile { it.isNotEmpty() }.toList()
                        val headers = head.drop(1).associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
                        val body = ByteArray(headers["content-length"]?.toInt() ?: 0)
                        var read = 0
                        while (read < body.size) read += input.read(body, read, body.size - read).also { if (it < 0) throw IOException() }
                        requests += Request(head.first(), headers, body)
                        val reply = if (replies.isEmpty()) Reply("404 Not Found") else replies.removeAt(0)
                        val out = socket.getOutputStream()
                        out.write(
                            ("HTTP/1.1 ${reply.status}\r\n${reply.headers}Content-Length: ${reply.length}\r\n" +
                                "Connection: close\r\n\r\n").toByteArray(),
                        )
                        out.write(reply.body)
                        out.flush()
                    }
                } catch (e: IOException) {
                    // El cliente cuelga antes de tiempo o el test ha terminado.
                }
            }
        }
    }

    private fun InputStream.line(): String {
        val line = StringBuilder()
        while (true) {
            val c = read()
            if (c < 0 || c == '\n'.code) return line.toString().trimEnd('\r')
            line.append(c.toChar())
        }
    }

    @After
    fun tearDown() = server.close()

    private fun reply(json: String = "{}", status: String = "200 OK", headers: String = "") {
        replies += Reply(status, json.toByteArray(), headers)
    }

    private fun error(block: suspend () -> Unit): DriveException = try {
        runBlocking { block() }
        throw AssertionError("Tenía que fallar")
    } catch (e: DriveException) {
        e
    }

    @Test
    fun `reads the account`() = runBlocking {
        reply("""{"user":{"emailAddress":"a@example.com"}}""")
        assertEquals("a@example.com", client.account("t0k"))
        val request = requests.single()
        assertEquals("/drive/about?fields=user(emailAddress)", request.path)
        assertEquals("Bearer t0k", request.headers["authorization"])
        assertEquals("gymstuff", request.headers["user-agent"])
    }

    @Test
    fun `finds the oldest folder`() = runBlocking {
        reply("""{"files":[{"id":"vieja"},{"id":"nueva"}]}""")
        assertEquals("vieja", client.folder("t", "fotos", "raiz"))
        val path = requests.single().path
        assertTrue(path, "name='fotos' and trashed=false and 'raiz' in parents" in path)
        assertTrue(path, "orderBy=createdTime&" in path)
    }

    @Test
    fun `creates the folder when missing`() = runBlocking {
        reply("""{"files":[]}""")
        reply("""{"id":"nueva"}""")
        assertEquals("nueva", client.folder("t", "gymstuff"))
        val create = requests[1]
        assertEquals("POST", create.method)
        assertEquals("""{"name":"gymstuff","mimeType":"application/vnd.google-apps.folder"}""", create.text)
        reply("""{"files":[]}""")
        assertNull(client.findFolder("t", "gymstuff"))
        assertEquals(3, requests.size)
    }

    @Test
    fun `escapes quotes in the query`() = runBlocking {
        reply("""{"files":[]}""")
        client.findFolder("t", """it's a \ test&x=1""")
        val path = requests.single().path
        assertTrue(path, """name='it\'s a \\ test&x=1' and""" in path)
    }

    @Test
    fun `lists every page`() = runBlocking {
        reply("""{"nextPageToken":"p 2","files":[{"id":"1","name":"a","size":"12","createdTime":"2026-03-01T10:00:00.000Z","appProperties":{"tipo":"copia"}}]}""")
        reply("""{"files":[{"id":"2","name":"b"}]}""")
        val files = client.list("t", "dir")
        assertEquals(listOf("1", "2"), files.map { it.id })
        assertEquals(12, files[0].size)
        assertEquals("copia", files[0].appProperties["tipo"])
        assertTrue(requests[0].path, "pageSize=1000" in requests[0].path)
        assertTrue(requests[0].path, "orderBy=createdTime desc" in requests[0].path)
        assertTrue(requests[1].path, "pageToken=p 2" in requests[1].path)
    }

    @Test
    fun `uploads in two steps`() = runBlocking {
        val bytes = ByteArray(200_000) { (it % 251).toByte() }
        val file = folder.newFile().apply { writeBytes(bytes) }
        reply(headers = "Location: $base/session/1\r\n")
        reply("""{"id":"x"}""")
        client.upload("t", file, "copia.zip", "application/zip", "dir", mapOf("tipo" to "copia"))
        val (start, send) = requests
        assertEquals("POST", start.method)
        assertEquals("/upload/files?uploadType=resumable&fields=id", start.path)
        assertEquals("""{"name":"copia.zip","parents":["dir"],"appProperties":{"tipo":"copia"}}""", start.text)
        assertEquals("application/zip", start.headers["x-upload-content-type"])
        assertEquals("200000", start.headers["x-upload-content-length"])
        assertEquals("PUT", send.method)
        assertEquals("/session/1", send.path)
        assertEquals("200000", send.headers["content-length"])
        assertEquals("application/zip", send.headers["content-type"])
        assertEquals("Bearer t", send.headers["authorization"])
        assertArrayEquals(bytes, send.body)
    }

    @Test
    fun `an upload without session or with an expired token fails`() {
        val file = folder.newFile().apply { writeText("x") }
        reply()
        assertEquals(DriveError.OTHER, error { client.upload("t", file, "a", "image/jpeg", "dir") }.error)
        reply(headers = "Location: $base/session/1\r\n")
        reply(status = "401 Unauthorized")
        val e = error { client.upload("t", file, "a", "image/jpeg", "dir") }
        assertEquals(DriveError.PERMISSION, e.error)
        assertTrue(e.unauthorized)
    }

    @Test
    fun `a local file failure is not being offline`() {
        reply(headers = "Location: $base/session/1\r\n")
        assertEquals(DriveError.OTHER, error { client.upload("t", File(folder.root, "no"), "a", "image/jpeg", "dir") }.error)
        replies.clear()
        reply("contenido")
        assertEquals(DriveError.OTHER, error { client.download("t", "id", File(folder.root, "no/existe")) }.error)
    }

    @Test
    fun `downloads the whole file or nothing`() = runBlocking {
        val target = File(folder.root, "copia.zip")
        reply("contenido")
        client.download("t", "abc", target)
        assertEquals("contenido", target.readText())
        assertEquals("/drive/files/abc?alt=media", requests.single().path)
        target.delete()
        replies += Reply(body = "conte".toByteArray(), length = 9)
        assertEquals(DriveError.OFFLINE, error { client.download("t", "abc", target) }.error)
        assertEquals(emptyList<String>(), folder.root.list()!!.toList())
    }

    @Test
    fun `trashes with a method override`() = runBlocking {
        reply()
        client.trash("t", "abc")
        val request = requests.single()
        assertEquals("POST", request.method)
        assertEquals("/drive/files/abc?fields=id", request.path)
        assertEquals("PATCH", request.headers["x-http-method-override"])
        assertEquals("""{"trashed":true}""", request.text)
    }

    @Test
    fun `classifies the errors`() {
        fun of(status: String, reason: String? = null): DriveException {
            reply(reason?.let { """{"error":{"code":403,"errors":[{"reason":"$it"}]}}""" } ?: "<html>", status)
            return error { client.list("t", "dir") }
        }
        assertEquals(DriveError.PERMISSION, of("401 Unauthorized").error)
        val forbidden = mapOf(
            "storageQuotaExceeded" to DriveError.FULL,
            "rateLimitExceeded" to DriveError.BUSY,
            "userRateLimitExceeded" to DriveError.BUSY,
            "accessNotConfigured" to DriveError.UNREGISTERED,
            "insufficientPermissions" to DriveError.PERMISSION,
            "insufficientFilePermissions" to DriveError.PERMISSION,
            "appNotAuthorizedToFile" to DriveError.PERMISSION,
            "domainPolicy" to DriveError.OTHER,
        )
        forbidden.forEach { (reason, expected) ->
            val e = of("403 Forbidden", reason)
            assertEquals(reason, expected, e.error)
            assertTrue(!e.unauthorized)
        }
        assertEquals(DriveError.OTHER, of("403 Forbidden").error)
        assertEquals(DriveError.BUSY, of("429 Too Many Requests").error)
        assertEquals(DriveError.BUSY, of("500 Internal Server Error").error)
        assertEquals(DriveError.BUSY, of("503 Service Unavailable").error)
        assertEquals(DriveError.OTHER, of("404 Not Found").error)
        reply("<html>")
        assertEquals(DriveError.OTHER, error { client.list("t", "dir") }.error)
        server.close()
        assertEquals(DriveError.OFFLINE, error { client.list("t", "dir") }.error)
    }
}
