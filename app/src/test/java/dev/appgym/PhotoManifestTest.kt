package dev.appgym

import dev.appgym.data.repo.PhotoRef
import dev.appgym.data.repo.UserError
import dev.appgym.data.repo.encodeManifest
import dev.appgym.data.repo.fillPhotos
import dev.appgym.data.repo.parseManifest
import dev.appgym.data.repo.readManifest
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PhotoManifestTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val photos = listOf(PhotoRef("a.jpg", 3), PhotoRef("exercise_b.jpg", 5))

    private fun zip(vararg entries: Pair<String, String>): File = folder.newFile().also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
            }
        }
    }

    @Test
    fun `reads what it writes`() {
        assertEquals(photos, parseManifest(encodeManifest(photos)))
        assertEquals(photos, readManifest(zip("gymstuff.db" to "x", "fotos.json" to encodeManifest(photos))))
    }

    @Test
    fun `a zip without manifest has no photos`() {
        assertEquals(emptyList<PhotoRef>(), readManifest(zip("gymstuff.db" to "x")))
    }

    @Test
    fun `rejects unsafe names and damaged files`() {
        listOf("../x", "a/b", "a\\b", "/etc/x", "", " ", ".", "..").forEach { name ->
            assertThrows(name, UserError::class.java) { parseManifest(encodeManifest(listOf(PhotoRef(name, 1)))) }
        }
        assertThrows(UserError::class.java) { parseManifest("{") }
        assertThrows(UserError::class.java) { parseManifest("""[{"name":"a"}]""") }
        assertThrows(UserError::class.java) { readManifest(folder.newFile()) }
    }

    @Test
    fun `fills from the download first and then from the phone`() {
        val target = folder.newFolder("target")
        val from = folder.newFolder("from")
        val current = folder.newFolder("current")
        File(target, "zip.jpg").writeText("zip")
        File(from, "zip.jpg").writeText("otra")
        File(from, "bajada.jpg").writeText("bajada")
        File(current, "bajada.jpg").writeText("vieja")
        File(current, "igual.jpg").writeText("abc")
        File(current, "distinta.jpg").writeText("abcdef")
        val manifest = listOf("zip.jpg", "bajada.jpg", "igual.jpg", "distinta.jpg", "perdida.jpg").map { PhotoRef(it, 3) }

        assertEquals(2, fillPhotos(manifest, target, from, current))
        assertEquals(listOf("bajada.jpg", "igual.jpg", "zip.jpg"), target.list()!!.sorted())
        assertEquals("zip", File(target, "zip.jpg").readText())
        assertEquals("bajada", File(target, "bajada.jpg").readText())
    }

    @Test
    fun `fills without a download folder`() {
        val target = folder.newFolder("target")
        val current = folder.newFolder("current")
        File(current, "a.jpg").writeText("abc")
        assertEquals(1, fillPhotos(photos, target, null, current))
        assertEquals(listOf("a.jpg"), target.list()!!.toList())
    }
}
