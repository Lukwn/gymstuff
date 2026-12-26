package dev.appgym

import dev.appgym.data.repo.Release
import dev.appgym.data.repo.UpdateClient
import dev.appgym.data.repo.UserError
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdateClientTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class Reply(val status: String, val body: ByteArray, val headers: String = "", val length: Int = body.size)

    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val base = "http://127.0.0.1:${server.localPort}"
    private val replies = ConcurrentHashMap<String, Reply>()
    private val requests = CopyOnWriteArrayList<String>()
    private val apk = ByteArray(300_000) { (it % 251).toByte() }

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                try {
                    server.accept().use { socket ->
                        val reader = socket.getInputStream().bufferedReader()
                        val head = generateSequence { reader.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                        requests += head.joinToString("\n")
                        val reply = replies[head.first().split(' ')[1]] ?: Reply("404 Not Found", ByteArray(0))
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

    @After
    fun tearDown() = server.close()

    private val client = UpdateClient("$base/latest", "$base/download/")

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun json(
        url: String = "$base/download/gymstuff-0.4.0.apk",
        name: String = "gymstuff-0.4.0.apk",
        state: String = "uploaded",
        digest: String = "\"sha256:${sha256(apk)}\"",
    ) = """{"tag_name":"v0.4.0","body":"- **Nuevo**","draft":false,"assets":[{"name":"$name","state":"$state",
        "size":${apk.size},"digest":$digest,"browser_download_url":"$url","id":1}]}"""

    private fun publish(text: String = json(), status: String = "200 OK") {
        replies["/latest"] = Reply(status, text.toByteArray())
    }

    private fun serve(body: ByteArray = apk, length: Int = body.size) {
        replies["/download/gymstuff-0.4.0.apk"] = Reply("200 OK", body, length = length)
    }

    private fun release(sha256: String? = sha256(apk)) =
        Release("0.4.0", "", "$base/download/gymstuff-0.4.0.apk", apk.size.toLong(), sha256)

    private fun target() = File(folder.root, "gymstuff-0.4.0.apk")

    private fun error(block: suspend () -> Unit): String = try {
        runBlocking { block() }
        throw AssertionError("Tenía que fallar")
    } catch (e: UserError) {
        e.message!!
    }

    private fun failedDownload(release: Release = release()): String {
        val message = error { client.download(release, target()) {} }
        assertEquals(emptyList<String>(), folder.root.list()!!.toList())
        return message
    }

    @Test
    fun `reads the latest release`() = runBlocking {
        publish()
        val release = client.latest()
        assertEquals(Release("0.4.0", "- **Nuevo**", "$base/download/gymstuff-0.4.0.apk", apk.size.toLong(), sha256(apk)), release)
        val request = requests.single()
        assertTrue(request, "User-Agent: gymstuff" in request)
        assertTrue(request, "Accept: application/vnd.github+json" in request)
        assertTrue(request, "X-GitHub-Api-Version: 2022-11-28" in request)
    }

    @Test
    fun `downloads following a redirect`() = runBlocking {
        replies["/download/gymstuff-0.4.0.apk"] = Reply("302 Found", ByteArray(0), "Location: $base/assets/apk\r\n")
        replies["/assets/apk"] = Reply("200 OK", apk)
        var last = 0L
        client.download(release(), target()) { last = it }
        assertArrayEquals(apk, target().readBytes())
        assertEquals(apk.size.toLong(), last)
        assertEquals(listOf(target().name), folder.root.list()!!.toList())
    }

    @Test
    fun `downloads without digest`() = runBlocking {
        publish(json(digest = "null"))
        serve()
        val release = client.latest()
        assertNull(release.sha256)
        client.download(release, target()) {}
        assertArrayEquals(apk, target().readBytes())
    }

    @Test
    fun `explains http errors`() {
        publish(status = "403 Forbidden")
        assertTrue("limitado" in error { client.latest() })
        publish(status = "429 Too Many Requests")
        assertTrue("limitado" in error { client.latest() })
        publish(status = "404 Not Found")
        assertEquals("No hay versiones publicadas.", error { client.latest() })
        publish(status = "500 Internal Server Error")
        assertTrue("500" in error { client.latest() })
    }

    @Test
    fun `rejects unreadable answers`() {
        publish("<html>")
        assertTrue("no se entiende" in error { client.latest() })
        publish("""{"assets":[]}""")
        assertTrue("no se entiende" in error { client.latest() })
    }

    @Test
    fun `needs an apk under the expected address`() {
        listOf(
            json(name = "otra.apk"),
            json(state = "starter"),
            json(url = "$base/otro/gymstuff-0.4.0.apk"),
            """{"tag_name":"v0.4.0","body":null,"assets":[]}""",
        ).forEach {
            publish(it)
            assertTrue("no trae el fichero" in error { client.latest() })
        }
    }

    @Test
    fun `reports no connection`() {
        server.close()
        assertTrue("No hay conexión" in error { client.latest() })
        assertTrue("No hay conexión" in failedDownload())
    }

    @Test
    fun `leaves nothing when the content is cut short`() {
        serve(apk.copyOf(1000), length = apk.size)
        assertTrue("a medias" in failedDownload())
        serve(apk.copyOf(1000))
        assertTrue("a medias" in failedDownload())
    }

    @Test
    fun `leaves nothing when the content is wrong`() {
        serve()
        assertTrue("dañado" in failedDownload(release(sha256 = sha256(ByteArray(1)))))
        serve(apk + 0)
        assertTrue("dañado" in failedDownload())
    }

    @Test
    fun `cancelling leaves nothing and is not an error`() {
        serve()
        var thrown: Throwable? = null
        runBlocking {
            launch {
                try {
                    client.download(release(), target()) { this@launch.cancel() }
                } catch (e: Throwable) {
                    thrown = e
                    throw e
                }
            }.join()
        }
        assertTrue("$thrown", thrown is CancellationException)
        assertEquals(emptyList<String>(), folder.root.list()!!.toList())
    }
}
