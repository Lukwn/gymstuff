package dev.appgym

import dev.appgym.data.repo.ImportPipeline
import dev.appgym.data.repo.InvalidCopy
import dev.appgym.data.repo.Transfer
import dev.appgym.data.repo.UserError
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ImportPipelineTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob())
    private val imported = CopyOnWriteArrayList<Int>()
    private val failed = CopyOnWriteArrayList<Pair<Int, String?>>()

    /** Suelta las descargas que simulan estar bloqueadas. */
    private val release = CountDownLatch(1)

    @Volatile
    private var cancelled = false

    @After
    fun tearDown() {
        release.countDown()
        scope.cancel()
    }

    private fun block() {
        release.await(10, TimeUnit.SECONDS)
    }

    private fun run(
        count: Int,
        stallMillis: Long = 5_000,
        download: (Int, File, Transfer) -> Unit = { n, file, _ -> file.writeText("$n") },
        import: suspend (Int) -> Unit = {},
    ): ImportPipeline.Outcome = runBlocking {
        ImportPipeline(scope, { cancelled }, stallMillis, pollMillis = 5).run(
            items = (1..count).toList(),
            newTemp = { File.createTempFile("gymup", ".db", folder.root) },
            download = download,
            import = { n, file ->
                assertEquals("$n", file.readText())
                File(file.path + "-journal").writeText("x")
                import(n)
                imported += n
            },
            onFailure = { n, e -> failed += n to e.message },
            onPhase = { _, _ -> },
        )
    }

    private fun temps() = folder.root.list().orEmpty().toList()

    /** Los trabajos abandonados pueden volver a crear su temporal y lo borran al terminar: hay que esperarlos. */
    private fun assertNoTemps() {
        release.countDown()
        runBlocking { scope.coroutineContext.job.children.forEach { it.join() } }
        assertEquals(emptyList<String>(), temps())
    }

    @Test
    fun `nunca mas de cuatro temporales ni descargas a la vez`() {
        val running = AtomicInteger()
        val most = AtomicInteger()
        val files = AtomicInteger()
        run(
            12,
            download = { n, file, _ ->
                most.accumulateAndGet(running.incrementAndGet(), ::maxOf)
                Thread.sleep(10)
                file.writeText("$n")
                running.decrementAndGet()
            },
            import = {
                delay(20)
                files.accumulateAndGet(temps().count { it.endsWith(".db") }, ::maxOf)
            },
        )
        assertEquals((1..12).toList(), imported)
        assertTrue(most.get() in 2..4)
        assertEquals(4, files.get())
        assertNoTemps()
    }

    @Test
    fun `importa en orden aunque las descargas acaben desordenadas`() {
        run(8, download = { n, file, _ ->
            Thread.sleep((4 - n % 4) * 15L)
            file.writeText("$n")
        })
        assertEquals((1..8).toList(), imported)
        assertNoTemps()
    }

    @Test
    fun `una descarga que no responde se abandona y sigue el resto`() {
        val signalled = CountDownLatch(1)
        run(6, stallMillis = 1_000, download = { n, file, transfer ->
            if (n == 2) {
                transfer.onAbandon { signalled.countDown() }
                block()
            }
            file.writeText("$n")
        })
        assertEquals(listOf(1, 3, 4, 5, 6), imported)
        assertEquals(listOf(2 to "La descarga no responde."), failed)
        assertEquals(0, signalled.count)
        assertNoTemps()
    }

    @Test
    fun `una descarga lenta que avanza no se abandona`() {
        run(1, stallMillis = 600, download = { n, file, transfer ->
            repeat(10) {
                Thread.sleep(100)
                transfer.advance()
            }
            file.writeText("$n")
        })
        assertEquals(listOf(1), imported)
        assertNoTemps()
    }

    @Test
    fun `cancelar mientras se espera vuelve enseguida y conserva lo importado`() {
        val second = CountDownLatch(1)
        val start = System.currentTimeMillis()
        val outcome = run(
            8,
            download = { n, file, _ ->
                if (n == 3) {
                    second.await(5, TimeUnit.SECONDS)
                    Thread.sleep(50)
                    cancelled = true
                    block()
                }
                file.writeText("$n")
            },
            import = { if (it == 2) second.countDown() },
        )
        assertTrue(outcome.cancelled)
        assertTrue(System.currentTimeMillis() - start < 3_000)
        assertEquals(listOf(1, 2), imported)
        assertTrue(failed.isEmpty())
        assertNoTemps()
    }

    @Test
    fun `cancelar durante una importacion la termina y no empieza mas`() {
        val outcome = run(8, import = { if (it == 2) cancelled = true })
        assertTrue(outcome.cancelled)
        assertEquals(listOf(1, 2), imported)
        assertNoTemps()
    }

    @Test
    fun `cancelar antes de la primera`() {
        cancelled = true
        val downloads = AtomicInteger()
        val outcome = run(5, download = { _, _, _ -> downloads.incrementAndGet() })
        assertTrue(outcome.cancelled)
        assertEquals(0, downloads.get())
        assertTrue(imported.isEmpty())
        assertNoTemps()
    }

    @Test
    fun `para tras cuatro fallos de descarga seguidos`() {
        val outcome = run(10, download = { n, file, _ ->
            if (n > 1) throw IOException("sin red")
            file.writeText("$n")
        })
        assertFalse(outcome.cancelled)
        assertEquals(5, outcome.stopped)
        assertEquals(listOf(2, 3, 4, 5), failed.map { it.first })
        assertNoTemps()
    }

    @Test
    fun `un exito o un fichero no valido reinician la cuenta`() {
        val outcome = run(12, download = { n, file, _ ->
            if (n == 8) throw InvalidCopy(UserError("no vale"))
            if (n != 4 && n != 12) throw IOException("sin red")
            file.writeText("$n")
        })
        assertEquals(0, outcome.stopped)
        assertEquals(listOf(4, 12), imported)
        assertEquals(10, failed.size)
        assertEquals("no vale", failed.single { it.first == 8 }.second)
        assertNoTemps()
    }

    @Test
    fun `un error al importar no detiene el resto ni deja temporales`() {
        val outcome = run(6, import = { if (it < 6) throw UserError("mal") })
        assertEquals(0, outcome.stopped)
        assertEquals(listOf(6), imported)
        assertNoTemps()
    }
}
