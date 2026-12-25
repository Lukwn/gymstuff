package dev.appgym.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.appgym.domain.Muscle

/**
 * Figura propia, dibujada con trazados. Cada lado ocupa 100×200 y solo se define la mitad izquierda:
 * la derecha es su reflejo sobre x = 50.
 */
private object Body {
    private fun path(d: String) = PathParser().parsePathString(d).toPath()

    private fun mirrored(d: String): Path {
        val half = path(d)
        val other = Path().apply {
            addPath(half)
            transform(Matrix().apply { translate(100f, 0f); scale(-1f, 1f) })
        }
        return Path().apply { op(half, other, PathOperation.Union) }
    }

    /** Silueta: cabeza, tronco, brazo con mano y pierna con pie. */
    val outline: Path by lazy {
        mirrored(
            "M50,2 C43.5,2 40.5,7 41,13.5 C41.4,18.5 44,22.5 45.2,24 L45,28.5 C42,31 35,31.5 30.5,33 " +
                "C24.5,35 21.8,39.5 21.8,45 C21.5,52 19.8,57 18.6,63 C17,70 14.6,78 13.2,86 L12,92 " +
                "C10.4,95.5 9.6,100 10.6,103 C11.6,105.6 14.6,105.4 16,103 C17.4,100.4 17.8,96.5 18.2,93 " +
                "C20.6,86 24.2,78 26,71 C27.2,66 28.6,60 30.4,54 C31.6,60 34,67 34.6,74 C35,80 33.6,86 32.4,92 " +
                "C30.6,101 31,112 32.6,123 C33.6,131 34.4,138 34,145 C33.4,153 33.6,161 35.6,170 " +
                "C36.6,175 37.2,181 37,186 C35.4,189.5 32.6,192.5 32.8,195 C33,197.4 38,197.8 41,197.2 " +
                "C43.6,196.6 44,193.5 43.8,190 C43.6,184 44.4,177 45.4,170 C46.8,161 47,152 46.2,144 " +
                "C46.4,134 48.2,122 49.4,108 L50,108 Z"
        )
    }

    val front: Map<Muscle, Path> by lazy {
        mapOf(
            Muscle.NECK to mirrored("M46,24.5 L49.4,27 L49.4,32.5 L46.4,30.6 Z"),
            Muscle.TRAPS to mirrored("M44.8,28.8 L46,31.4 L41.5,33.4 L34.5,33 C38,32 42.5,31.2 44.8,28.8 Z"),
            Muscle.SHOULDERS to mirrored("M35.6,34 C29,33.6 23.6,37.6 23,44.6 C22.9,47.4 23.2,49.6 23.8,51 C27.4,49.4 30.6,45.6 32.4,41.4 C33.4,38.8 34.4,36.4 35.6,34 Z"),
            Muscle.CHEST to mirrored("M49.3,35.4 L41,34.6 C37,35.4 34.6,39.4 32.8,43.6 C31.8,46.6 32.2,50.4 35,52.8 C39.6,55.6 46,54.6 49.3,51.8 Z"),
            Muscle.BICEPS to mirrored("M31,47 C27.8,50.4 24,52.4 22.8,54 C21.6,58.6 21.6,63.6 23.4,66.4 C26,66.2 27.4,62.6 28.4,58.6 C29.4,54.8 30.8,51 31,47 Z"),
            Muscle.FOREARMS to mirrored("M20.6,63.8 C18.6,69 16,78.4 14.8,86.6 L18.2,88 C20.8,82 23.8,75.4 24.8,69.4 C23,69.4 21.4,67 20.6,63.8 Z"),
            Muscle.ABDOMINALS to mirrored(
                "M43.4,56.4 C45.4,56.4 47.8,55.8 49.3,55 L49.3,61.6 L42.9,62.4 Z " +
                    "M42.8,63.8 L49.3,63 L49.3,69.6 L42.6,70.2 Z M42.6,71.6 L49.3,71 L49.3,77.6 L42.6,78 Z " +
                    "M42.7,79.4 L49.3,79 L49.3,97.6 C46.4,94 43.4,87 42.7,79.4 Z " +
                    "M34,53.8 C36.4,56 39.4,57 42,56.8 L41.2,63 L41.1,80 C39.4,83.4 36.8,85.4 34.6,86 C35.8,81.4 36.4,76.6 35.8,72 C35.2,66 33.6,60 34,53.8 Z"
            ),
            Muscle.ABDUCTORS to mirrored("M34.2,87.8 C36,87.4 38,86.4 39.4,85 C39.4,91 37.2,97.4 33.2,102.6 C32.8,97.6 33.2,92.4 34.2,87.8 Z"),
            Muscle.ADDUCTORS to mirrored("M43.2,94 C45,97.6 47.4,100.6 49,102.4 C48.6,110 47.4,118.4 46.2,125 C45,115 43.4,104 43.2,94 Z"),
            Muscle.QUADRICEPS to mirrored(
                "M40.8,85.6 C41.6,96 43.6,110 44.4,121 C44.6,126.6 43.8,130.4 42.6,133 C40.8,129 40.2,124 39.9,117 C39.6,108 39.8,96 40.8,85.6 Z " +
                    "M38.6,97 C38.2,108 38.4,119 39.2,127 C39.6,131.4 39.4,135 38.2,137 C35.8,133.6 34.4,127 33.6,120 C33,114.6 32.8,109.4 33.2,105 C35.4,102.8 37.4,100 38.6,97 Z " +
                    "M45.4,127 C46,131.6 46,137 44.8,139.4 C43.2,139.6 42.6,137.4 43,134.8 C44.2,132.6 45,130 45.4,127 Z"
            ),
            Muscle.CALVES to mirrored(
                "M35.4,146 C34.6,153 35,162 37.4,171.4 C38,164 38,154 37.4,147 Z M44.8,146.6 C45.8,153 45.4,161.6 43.6,170 C42.4,163 42.4,153.6 43,147.4 Z"
            ),
        )
    }

    val back: Map<Muscle, Path> by lazy {
        mapOf(
            Muscle.NECK to mirrored("M45.9,22.6 L49.4,23.4 L49.4,28 L46,27.6 Z"),
            Muscle.TRAPS to mirrored("M45.8,28.8 L49.4,29.2 L49.4,62 C47.8,56 45.4,48.6 42,43.4 C39.6,39.6 37,36.4 34.6,33.4 C38.6,32.6 43,31.6 45.8,28.8 Z"),
            Muscle.SHOULDERS to mirrored("M33.4,34 C27.4,34.4 23.4,38.6 23,44.6 C22.9,47.4 23.2,49.4 23.8,51 C28,48.8 33,44.6 38,41.2 C36.8,38.6 35.2,36.2 33.4,34 Z"),
            Muscle.MIDDLE_BACK to mirrored("M38.8,42.4 C41.8,46.8 44.6,53 46.4,59 C42,58.4 36.6,55.2 33.4,50.6 C33.2,48.6 33.4,47 33.8,46 Z"),
            Muscle.LATS to mirrored("M32.4,51.4 C36,56.6 41.4,60 46.8,60.6 C47.8,64.4 48.4,68.6 48.6,72 C45.6,75.4 42.8,79.4 40.6,82 C38.6,78.4 36.8,74 35.8,69.4 C34.4,63.4 32.6,57 32.4,51.4 Z"),
            Muscle.LOWER_BACK to mirrored("M49.3,73 L49.3,90 C46.4,87.6 43,86 39.6,85.8 C42.4,82.4 45.8,77 49.3,73 Z"),
            Muscle.TRICEPS to mirrored("M31.2,47 C28,50.4 24.4,52 22.8,53.4 C21.4,58 20.8,62.6 21.4,65.8 C22.6,68 25,68.4 26,66.4 C28,61 30.6,54 31.2,47 Z"),
            Muscle.FOREARMS to mirrored("M20.2,66 C18.4,71 16,79 14.8,86.6 L18.2,88 C20.8,82 23.8,76 25,70 C23.2,70.4 21,69 20.2,66 Z"),
            Muscle.ABDUCTORS to mirrored("M35.2,82.6 C36.6,84.4 38,85.8 38.6,87 C36.4,89.6 34.6,93.4 33.4,97.4 C33,92 34,87 35.2,82.6 Z"),
            Muscle.GLUTES to mirrored("M39.8,87.4 C43.6,87.4 47.2,89.6 49.3,92.6 L49.3,107 C46.6,110.4 39.6,111 35.6,108.6 C33.2,105.8 33,101.6 34.2,97.6 C35.4,93.2 37.4,89.6 39.8,87.4 Z"),
            Muscle.ADDUCTORS to mirrored("M46.8,111.2 C47.6,110.8 48.4,110.2 49,109.6 C48.4,117 47.4,124 46.4,129 C46,123 46.2,117 46.8,111.2 Z"),
            Muscle.HAMSTRINGS to mirrored(
                "M33.4,109 C35.4,110.8 37.8,111.8 40,112 C39.6,121 39.6,131 38.6,141 C36.8,140.6 35.8,137 35.2,132 C34.2,124.6 33,116.6 33.4,109 Z " +
                    "M41.2,112.2 C42.8,112.2 44.4,112 45.6,111.6 C45,118 45.2,126 45.4,133 C45.4,138 45,141 43.6,141.4 C41.8,138 41,125 41.2,112.2 Z"
            ),
            Muscle.CALVES to mirrored(
                "M35.4,145 C37.4,144 39.2,145 39.7,147 C40.2,153 40.2,160 39.6,166 C37.6,166.4 36.2,163 35.4,158 C34.8,153.4 34.8,149 35.4,145 Z " +
                    "M41,147 C41.8,145 43.8,144 45.2,145 C46,150 45.8,156 45,161.4 C44.2,166.4 42.6,169 41,167.6 C40.6,161 40.6,153 41,147 Z"
            ),
        )
    }

    /** Músculos que se ven mejor de espaldas. */
    val seenFromBack = setOf(
        Muscle.LATS, Muscle.MIDDLE_BACK, Muscle.LOWER_BACK, Muscle.TRAPS, Muscle.TRICEPS,
        Muscle.GLUTES, Muscle.HAMSTRINGS, Muscle.CALVES,
    )
}

private fun DrawScope.figure(muscles: Map<Muscle, Path>, skin: Color, idle: Color, fill: (Muscle) -> Color?) {
    drawPath(Body.outline, skin)
    muscles.forEach { (m, p) -> drawPath(p, fill(m) ?: idle) }
}

/** Cuerpo de frente y de espaldas. [load]: 0..1 por músculo; los ausentes quedan en gris. */
@Composable
fun MuscleMap(load: Map<Muscle, Float>, modifier: Modifier = Modifier) {
    val skin = MaterialTheme.colorScheme.surfaceVariant
    val idle = lerp(skin, MaterialTheme.colorScheme.outline, 0.28f)
    val hot = MaterialTheme.colorScheme.primary
    val cold = lerp(idle, hot, 0.35f)
    val text = load.entries.filter { it.value > 0 }.sortedByDescending { it.value }.joinToString { it.key.label }
    Row(
        modifier.fillMaxWidth().semantics { contentDescription = if (text.isEmpty()) "Sin músculos trabajados" else "Músculos: $text" },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(Body.front, Body.back).forEach { side ->
            Canvas(Modifier.weight(1f).aspectRatio(0.5f)) {
                withTransform({ scale(size.width / 100f, size.width / 100f, androidx.compose.ui.geometry.Offset.Zero) }) {
                    figure(side, skin, idle) { m -> load[m]?.takeIf { it > 0f }?.let { lerp(cold, hot, it.coerceIn(0f, 1f)) } }
                }
            }
        }
    }
}

/** Insignia de un ejercicio: recorte de la figura centrado en su músculo principal. */
@Composable
fun MuscleBadge(muscle: Muscle, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val side = if (muscle in Body.seenFromBack) Body.back else Body.front
    val crop = remember(muscle) {
        val b = side.getValue(muscle).getBounds()
        val w = (maxOf(b.width, b.height) * 1.25f).coerceIn(34f, 62f)
        Rect(b.center.x - w / 2, b.center.y - w / 2, b.center.x + w / 2, b.center.y + w / 2)
    }
    val skin = MaterialTheme.colorScheme.surfaceVariant
    val idle = lerp(skin, MaterialTheme.colorScheme.outline, 0.28f)
    val hot = MaterialTheme.colorScheme.primary
    Canvas(
        modifier.size(size).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .semantics { contentDescription = muscle.label }
    ) {
        val k = this.size.width / crop.width
        withTransform({
            scale(k, k, androidx.compose.ui.geometry.Offset.Zero)
            translate(-crop.left, -crop.top)
        }) { figure(side, skin, idle) { if (it == muscle) hot else null } }
    }
}
