package dev.appgym.ui.components

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Scale
import coil3.toBitmap
import dev.appgym.App
import dev.appgym.data.db.Exercise
import dev.appgym.data.repo.AppAccent
import dev.appgym.domain.plateLoad
import dev.appgym.domain.spriteKey
import dev.appgym.domain.workoutKey
import dev.appgym.ui.theme.swatchColor
import java.io.File
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * La imagen de [ExerciseBadge] en un Bitmap, para la notificación. null si el ejercicio no tiene foto ni
 * ilustración (el muñeco de músculos no se dibuja) o si algo falla: la notificación sale sin ella.
 */
suspend fun exerciseBitmap(app: App, exercise: Exercise, entryId: Long, weightKg: Double?, sizePx: Int = 192): Bitmap? =
    try {
        withContext(Dispatchers.IO) { draw(app, exercise, entryId, weightKg, sizePx) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

private suspend fun draw(app: App, exercise: Exercise, entryId: Long, weightKg: Double?, sizePx: Int): Bitmap? {
    val art = app.illustrations.loaded()
    val entry = workoutKey(entryId)
    val photo = art.photo(exercise, entry)
    val id = art.resolve(exercise.id, exercise.catalogKey, entry)
    if (photo == null && id == null) return null

    val night = app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    // Al doble y reducido al final: las hojas grandes quedan más nítidas que las pequeñas.
    val side = sizePx * 2
    val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    // El gris neutro de las insignias: fuera de la app no hay tema de Compose.
    canvas.drawColor(if (night) 0xFF232323.toInt() else 0xFFE2E2E2.toInt())
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    if (photo != null) {
        val request = ImageRequest.Builder(app).data(File(photo)).size(side).scale(Scale.FILL).allowHardware(false).build()
        val source = (SingletonImageLoader.get(app).execute(request) as? SuccessResult)?.image?.toBitmap() ?: return null
        val crop = min(source.width, source.height)
        val left = (source.width - crop) / 2
        val top = (source.height - crop) / 2
        canvas.drawBitmap(source, Rect(left, top, left + crop, top + crop), Rect(0, 0, side, side), paint)
    } else {
        val settings = app.settings.get()
        val accent = if (settings.accent == AppAccent.DYNAMIC && Build.VERSION.SDK_INT >= 31) {
            if (night) dynamicDarkColorScheme(app).primary else dynamicLightColorScheme(app).primary
        } else {
            settings.accent.swatchColor()
        }
        paint.colorFilter = ColorMatrixColorFilter(illustrationMatrix(accent))
        val scene = art.plates.scenes[id]
        val load = if (scene == null || weightKg == null) null
        else plateLoad(weightKg, exercise.barKg, scene, settings.weightUnit, settings.plates())
        if (scene != null && load != null) {
            val sheet = decode(app.assets, "plates/$id.webp") ?: return null
            val thickness = art.plates.thickness
            val keys = load.perSide.mapNotNull { spriteKey(it, settings.weightUnit, thickness) }
            Painter(canvas, sheet, paint, side.toFloat(), 0).scene(scene, keys, thickness, keys.size, 1f)
        } else {
            val source = decode(app.assets, "illustrations/$id.webp") ?: return null
            canvas.drawBitmap(source, null, Rect(0, 0, side, side), paint)
        }
    }
    return Bitmap.createScaledBitmap(bitmap, sizePx, sizePx, true)
}
