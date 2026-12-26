package dev.appgym.data.repo

import java.io.File
import java.util.zip.ZipFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Entrada de las copias de Drive con las fotos que van aparte. Fuera de `photos/`. */
internal const val PHOTO_MANIFEST = "fotos.json"

/** Cambia, al contrario que las fotos: va siempre dentro de la copia. */
internal const val ILLUSTRATION_PICKS = "ilustraciones.json"

private const val MAX_MANIFEST = 16L * 1024 * 1024

@Serializable
data class PhotoRef(val name: String, val size: Long)

internal fun encodeManifest(photos: List<PhotoRef>): String = Json.encodeToString(photos)

internal fun parseManifest(text: String): List<PhotoRef> {
    val photos = try {
        Json.decodeFromString<List<PhotoRef>>(text)
    } catch (e: IllegalArgumentException) {
        throw UserError("La lista de fotos de la copia está dañada.", e)
    }
    val unsafe = photos.any { p -> p.name.isBlank() || p.name == "." || p.name == ".." || p.name.any { it == '/' || it == '\\' } }
    if (unsafe) throw UserError("La copia contiene rutas no válidas.")
    return photos
}

/** Lista vacía si el ZIP no lleva manifiesto. */
internal fun readManifest(zip: File): List<PhotoRef> {
    val text = try {
        ZipFile(zip).use { file ->
            val entry = file.getEntry(PHOTO_MANIFEST) ?: return emptyList()
            val out = java.io.ByteArrayOutputStream()
            file.getInputStream(entry).use { it.copyLimited(out, MAX_MANIFEST) }
            out.toString("UTF-8")
        }
    } catch (e: java.io.IOException) {
        throw UserError("El fichero no es una copia válida o está dañado.", e)
    }
    return parseManifest(text)
}

/**
 * Completa [target] con las fotos de [photos] que no tiene: de [from] o, si no, de [current] cuando coincide el
 * tamaño. Devuelve cuántas no están en ningún sitio.
 */
internal fun fillPhotos(photos: List<PhotoRef>, target: File, from: File?, current: File): Int = photos.count { photo ->
    val destination = File(target, photo.name)
    if (destination.exists()) return@count false
    val source = from?.let { File(it, photo.name) }?.takeIf { it.isFile }
        ?: File(current, photo.name).takeIf { it.isFile && it.length() == photo.size }
    source?.copyTo(destination)
    source == null
}
