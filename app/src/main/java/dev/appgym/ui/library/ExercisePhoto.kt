package dev.appgym.ui.library

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.MaterialTheme
import coil3.compose.AsyncImage
import dev.appgym.ui.components.Gutter
import java.io.File
import java.util.UUID

/** Prefijo que distingue estas fotos de las de progreso, en la misma carpeta. */
private const val PREFIX = "exercise_"

private fun photoDir(context: Context) = File(context.filesDir, "photos")

/** Ruta para una foto nueva; el fichero no se crea. */
internal fun newExercisePhoto(context: Context): File = File(photoDir(context).apply { mkdirs() }, "$PREFIX${UUID.randomUUID()}.jpg")

/** Copia la imagen elegida al almacenamiento de la app y devuelve su ruta. */
internal fun copyExercisePhoto(context: Context, uri: Uri): String? {
    val file = newExercisePhoto(context)
    return runCatching {
        context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use(input::copyTo) }
        file.absolutePath
    }.onFailure { file.delete() }.getOrNull()
}

/** Solo borra las fotos que creó [copyExercisePhoto]. */
internal fun deleteExercisePhoto(context: Context, path: String) {
    val file = File(path)
    if (file.parentFile == photoDir(context) && file.name.startsWith(PREFIX)) file.delete()
}

@Composable
internal fun ExercisePhoto(path: String, name: String) {
    AsyncImage(
        File(path),
        "Foto de $name",
        Modifier.fillMaxWidth().padding(horizontal = Gutter).aspectRatio(4f / 3f).clip(MaterialTheme.shapes.large),
        contentScale = ContentScale.Crop,
    )
}
