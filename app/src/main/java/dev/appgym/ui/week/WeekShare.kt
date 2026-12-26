package dev.appgym.ui.week

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.appgym.data.repo.BackupRepo
import dev.appgym.domain.WeekSummary
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.coverTitle
import dev.appgym.domain.shareFigures
import dev.appgym.domain.shareNote
import dev.appgym.domain.weekRangeShort
import dev.appgym.ui.settings.ShareRequest
import dev.appgym.ui.settings.share
import dev.appgym.ui.theme.BlockShape
import dev.appgym.ui.theme.gym
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ShareStory(frame: Frame, s: WeekSummary, unit: WeightUnit) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()

    fun send() {
        scope.launch {
            val image = layer.toImageBitmap().asAndroidBitmap()
            val file = withContext(Dispatchers.IO) {
                File(BackupRepo.shareDirectory(context), "gymstuff-semana-${s.start}.png").also { file ->
                    file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
            if (!context.share(ShareRequest(file, "image/png"))) {
                Toast.makeText(context, "No hay ninguna app para compartir", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(Modifier.offset(y = frame.top + 84.dp).fillMaxWidth().height(frame.height - 84.dp)) {
        Box(Modifier.fillMaxWidth(), Alignment.Center) {
            Card(s, unit, Modifier.drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            })
        }
        Text(shareNote(s.goal), Modifier.padding(start = 28.dp, end = 28.dp, top = 10.dp), color = colors.onSurfaceVariant, style = small())
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.fillMaxWidth().height(61.dp).background(gym.ink).clickable(role = Role.Button, onClick = ::send),
            contentAlignment = Alignment.Center,
        ) { Display("Compartir", d4(), color = gym.onInk) }
    }
}

/** La imagen que se comparte: mide siempre lo mismo, sea cual sea el móvil o la letra del sistema. */
@Composable
private fun Card(s: WeekSummary, unit: WeightUnit, modifier: Modifier) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1f)) {
        Box(modifier.requiredSize(288.dp, 512.dp).background(colors.background)) {
            Box(Modifier.fillMaxWidth().height(300.dp).clip(BlockShape(bottomEnd = 60.dp)).background(gym.obi)) {
                Text(weekRangeShort(s.start), Modifier.padding(14.dp), color = gym.onObi, style = body(14, 20, bold = true))
                Box(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 48.dp, bottom = 66.dp), Alignment.BottomStart) {
                    FitText(coverTitle(s.kind), condensed(94, 78), color = gym.onObi, maxLines = 2)
                }
            }
            Box(
                Modifier.offset(y = 245.dp).fillMaxWidth().height(267.dp).clip(BlockShape(topStart = 60.dp))
                    .background(colors.surfaceContainerHigh)
            ) {
                Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 66.dp)) {
                    shareFigures(s, unit).forEach { figure ->
                        Row(Modifier.padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Display(figure.value, condensed(46, 46), Modifier.alignByBaseline(), color = colors.onSurface)
                            Text(figure.label, Modifier.alignByBaseline(), color = colors.onSurface, style = body(), maxLines = 2)
                        }
                    }
                }
                Display("gymstuff", d5(), Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 12.dp), color = colors.onSurface)
            }
        }
    }
}
