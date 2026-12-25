package dev.appgym.ui.tools

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.domain.Activity
import dev.appgym.domain.BodyCalc
import dev.appgym.domain.Calc
import dev.appgym.domain.CardioActivity
import dev.appgym.domain.Fmt
import dev.appgym.domain.MeasureType
import dev.appgym.domain.Sex
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.enumOrNull
import dev.appgym.ui.body.DecimalField
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.Stat
import dev.appgym.ui.components.Subscreen
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import kotlinx.coroutines.flow.map

private class CalculatorsVm(val app: App) : ViewModel() {
    /** Última medida de cada tipo; la consulta llega de la más reciente a la más antigua. */
    val latest = app.db.body().measures()
        .map { all -> all.groupBy { it.type }.mapValues { it.value.first().value } }
        .state(null)
}

private enum class Calculator(val label: String, val detail: String, val icon: ImageVector) {
    ONE_REP_MAX("1RM", "Máximo a una repetición y porcentajes", Icons.Outlined.FitnessCenter),
    PLATES("Discos", "Qué poner a cada lado de la barra", Icons.Outlined.Calculate),
    BMI("IMC", "Relación entre peso y altura", Icons.Outlined.MonitorWeight),
    ENERGY("Gasto diario", "Metabolismo basal y actividad", Icons.Outlined.LocalFireDepartment),
    BODY_FAT("Grasa corporal", "A partir de perímetros", Icons.Outlined.Percent),
    HEART("Pulso", "Frecuencia máxima y zonas", Icons.Outlined.FavoriteBorder),
    CALORIES("Calorías quemadas", "Según actividad y duración", Icons.AutoMirrored.Outlined.DirectionsRun),
    PROPORTIONS("Proporciones", "Medidas orientativas según tu muñeca", Icons.Outlined.Accessibility),
}

@Composable
fun CalculatorsScreen(nav: NavController) {
    val vm = appViewModel { CalculatorsVm(it) }
    val latest by vm.latest.collectAsStateWithLifecycle()
    val settings by vm.app.settings.state.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf<Calculator?>(null) }

    val close = { open = null }
    Subscreen(
        open,
        onClose = close,
        content = { calculator ->
            Screen(calculator.label, onBack = close) { padding ->
                val values = latest ?: return@Screen Loading(Modifier.padding(padding))
                val weight = settings.weightUnit
                when (calculator) {
                    Calculator.ONE_REP_MAX -> OneRepMax(padding, weight)
                    Calculator.PLATES -> Plates(padding, weight)
                    Calculator.BMI -> Bmi(padding, values, weight)
                    Calculator.ENERGY -> Energy(padding, values, weight)
                    Calculator.BODY_FAT -> BodyFat(padding, values)
                    Calculator.HEART -> Heart(padding)
                    Calculator.CALORIES -> Calories(padding, values, weight)
                    Calculator.PROPORTIONS -> Proportions(padding, values)
                }
            }
        },
    ) {
        Screen("Calculadoras", onBack = { nav.popBackStack() }) { padding ->
            LazyColumn(contentPadding = padding) {
                items(Calculator.entries.size) { i ->
                    val item = Calculator.entries[i]
                    ListRow(item.label, detail = item.detail, leading = { Icon(item.icon, null) }, onClick = { open = item })
                }
            }
        }
    }
}

// --- Piezas comunes ---

@Composable
private fun Form(padding: PaddingValues, note: String, content: @Composable () -> Unit) {
    LazyColumn(Modifier.imePadding(), contentPadding = padding) {
        item {
            content()
            Text(
                "$note Son estimaciones orientativas.",
                Modifier.padding(horizontal = Gutter, vertical = 16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Input(label: String, value: String, suffix: String?, onChange: (String) -> Unit) {
    DecimalField(label, value, onChange, Modifier.padding(horizontal = Gutter, vertical = 4.dp), suffix)
}

/** Resultado principal; sin datos suficientes muestra qué falta. */
@Composable
private fun Result(value: String?, label: String) {
    Panel(Modifier.padding(vertical = 8.dp)) {
        if (value == null) Text(
            "Completa los datos con valores realistas para ver el resultado.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        ) else Stat(value, label)
    }
}

private fun initial(values: Map<MeasureType, Double>, type: MeasureType, factor: Double = 1.0): String =
    values[type]?.let { Fmt.num(it * factor, 1) }.orEmpty()

private fun kg(text: String, unit: WeightUnit): Double? = Fmt.parse(text)?.let { Fmt.toKg(it, unit) }

private fun prefs(context: Context) = context.getSharedPreferences("calculators", Context.MODE_PRIVATE)

/** Sexo y edad no son medidas: se recuerdan aparte. */
@Composable
private fun sexInput(): Sex {
    val context = LocalContext.current
    var sex by remember { mutableStateOf(enumOrNull<Sex>(prefs(context).getString("sex", null)) ?: Sex.MALE) }
    ChipRow(Sex.entries, { it == sex }, { it.label }, {
        sex = it
        prefs(context).edit { putString("sex", it.name) }
    })
    return sex
}

@Composable
private fun ageInput(): Int? {
    val context = LocalContext.current
    var age by remember { mutableStateOf(prefs(context).getString("age", "").orEmpty()) }
    Input("Edad", age, "años") {
        age = it
        prefs(context).edit { putString("age", it) }
    }
    return age.toIntOrNull()
}

// --- Calculadoras ---

@Composable
private fun OneRepMax(padding: PaddingValues, unit: WeightUnit) {
    var weight by rememberSaveable { mutableStateOf("") }
    var reps by rememberSaveable { mutableStateOf("") }
    val w = Fmt.parse(weight)
    val r = Fmt.parse(reps)
    val max = if (w != null && r != null) Calc.oneRepMax(w, r) else null
    Form(padding, "Fórmula de Epley, fiable hasta unas 15 repeticiones.") {
        Input("Peso levantado", weight, unit.label) { weight = it }
        Input("Repeticiones (1 a 15)", reps, null) { reps = it }
        Result(max?.let { "${Fmt.num(it, 1)} ${unit.label}" }, "1RM estimado")
        BodyCalc.percentTable(max)?.let { rows ->
            SectionTitle("Porcentajes")
            rows.forEach { row ->
                ListRow(
                    "${row.percent} %",
                    detail = if (row.reps == 1) "1 repetición" else "unas ${row.reps} repeticiones",
                    trailing = { Text("${Fmt.num(row.weight, 1)} ${unit.label}", style = MaterialTheme.typography.headlineSmall) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Plates(padding: PaddingValues, unit: WeightUnit) {
    val bars = if (unit == WeightUnit.KG) listOf(20.0, 15.0, 10.0) else listOf(45.0, 35.0, 15.0)
    val sizes = if (unit == WeightUnit.KG) listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25, 0.5)
    else listOf(55.0, 45.0, 35.0, 25.0, 10.0, 5.0, 2.5)
    val context = LocalContext.current
    val key = "plates_${unit.name}"
    var target by rememberSaveable { mutableStateOf("") }
    var bar by rememberSaveable { mutableStateOf(bars.first()) }
    var available by remember(unit) {
        val stored = prefs(context).getString(key, null)?.split(';')?.mapNotNull { it.toDoubleOrNull() }
        // Por defecto, todos menos el más pequeño (en kg) o el más grande (en lb), que no suelen estar.
        mutableStateOf(stored?.toSet() ?: (sizes - if (unit == WeightUnit.KG) 0.5 else 55.0).toSet())
    }
    val goal = Fmt.parse(target)
    val load = BodyCalc.plates(goal, bar, available.toList())

    Form(padding, "Se reparte la misma carga a cada lado, sin contar cierres.") {
        Input("Peso objetivo", target, unit.label) { target = it }
        SectionTitle("Barra")
        ChipRow(bars, { it == bar }, { "${Fmt.num(it)} ${unit.label}" }, { bar = it })
        SectionTitle("Discos disponibles")
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            sizes.forEach { size ->
                FilterChip(
                    size in available,
                    {
                        available = if (size in available) available - size else available + size
                        prefs(context).edit { putString(key, available.joinToString(";")) }
                    },
                    { Text(Fmt.num(size)) },
                )
            }
        }
        when {
            goal != null && goal < bar -> Panel(Modifier.padding(vertical = 8.dp)) {
                Text("El objetivo pesa menos que la barra.", color = MaterialTheme.colorScheme.error)
            }
            load == null -> Result(null, "")
            else -> Panel(Modifier.padding(vertical = 8.dp)) {
                if (!load.exact) Text(
                    "No se puede cuadrar con estos discos. Lo más cercano por debajo es " +
                        "${Fmt.num(load.total)} ${unit.label}: faltan ${Fmt.num(load.missing)} ${unit.label}.",
                    Modifier.padding(bottom = 12.dp),
                    color = MaterialTheme.colorScheme.error,
                )
                val perSide = load.perSide.groupBy { it }.entries.joinToString(" + ") { (size, all) ->
                    if (all.size == 1) Fmt.num(size) else "${all.size} × ${Fmt.num(size)}"
                }
                Text("Por cada lado, en ${unit.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(perSide.ifEmpty { "Sin discos" }, style = MaterialTheme.typography.headlineMedium)
                Text("Total ${Fmt.num(load.total)} ${unit.label}", Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun Bmi(padding: PaddingValues, values: Map<MeasureType, Double>, unit: WeightUnit) {
    var weight by rememberSaveable { mutableStateOf(initial(values, MeasureType.BODY_WEIGHT, unit.perKg)) }
    var height by rememberSaveable { mutableStateOf(initial(values, MeasureType.HEIGHT)) }
    val bmi = BodyCalc.bmi(kg(weight, unit), Fmt.parse(height))
    Form(padding, "El IMC no distingue músculo de grasa.") {
        Input("Peso", weight, unit.label) { weight = it }
        Input("Altura", height, "cm") { height = it }
        Result(bmi?.let { Fmt.num(it, 1) }, bmi?.let { BodyCalc.bmiCategory(it) }.orEmpty())
    }
}

@Composable
private fun Energy(padding: PaddingValues, values: Map<MeasureType, Double>, unit: WeightUnit) {
    var weight by rememberSaveable { mutableStateOf(initial(values, MeasureType.BODY_WEIGHT, unit.perKg)) }
    var height by rememberSaveable { mutableStateOf(initial(values, MeasureType.HEIGHT)) }
    var activity by rememberSaveable { mutableStateOf(Activity.MODERATE) }
    Form(padding, "Fórmula de Mifflin-St Jeor multiplicada por tu nivel de actividad.") {
        val sex = sexInput()
        val age = ageInput()
        Input("Peso", weight, unit.label) { weight = it }
        Input("Altura", height, "cm") { height = it }
        SectionTitle("Actividad")
        ChipRow(Activity.entries, { it == activity }, { it.label }, { activity = it })
        val bmr = BodyCalc.bmr(sex, kg(weight, unit), Fmt.parse(height), age)
        Result(bmr?.let { "${Fmt.big(it * activity.factor)} kcal" }, "Gasto diario")
        if (bmr != null) Result("${Fmt.big(bmr)} kcal", "Metabolismo basal")
    }
}

@Composable
private fun BodyFat(padding: PaddingValues, values: Map<MeasureType, Double>) {
    var height by rememberSaveable { mutableStateOf(initial(values, MeasureType.HEIGHT)) }
    var neck by rememberSaveable { mutableStateOf(initial(values, MeasureType.NECK)) }
    var waist by rememberSaveable { mutableStateOf(initial(values, MeasureType.WAIST)) }
    var hips by rememberSaveable { mutableStateOf(initial(values, MeasureType.HIPS)) }
    Form(padding, "Método de la Marina de EE. UU. Mide sin apretar la cinta.") {
        val sex = sexInput()
        Input("Altura", height, "cm") { height = it }
        Input("Cuello", neck, "cm") { neck = it }
        Input("Cintura", waist, "cm") { waist = it }
        if (sex == Sex.FEMALE) Input("Cadera", hips, "cm") { hips = it }
        val fat = BodyCalc.bodyFat(sex, Fmt.parse(height), Fmt.parse(neck), Fmt.parse(waist), Fmt.parse(hips))
        Result(fat?.let { "${Fmt.num(it, 1)} %" }, "Grasa corporal")
    }
}

@Composable
private fun Heart(padding: PaddingValues) {
    Form(padding, "Frecuencia máxima calculada como 208 − 0,7 × edad.") {
        val age = ageInput()
        Result(BodyCalc.maxHeartRate(age)?.let { "$it ppm" }, "Frecuencia máxima")
        BodyCalc.heartZones(age)?.let { zones ->
            SectionTitle("Zonas")
            zones.forEach { zone ->
                ListRow(
                    zone.name,
                    detail = "${zone.fromPercent} a ${zone.toPercent} %",
                    trailing = { Text("${zone.from}–${zone.to}", style = MaterialTheme.typography.headlineSmall) },
                )
            }
        }
    }
}

@Composable
private fun Calories(padding: PaddingValues, values: Map<MeasureType, Double>, unit: WeightUnit) {
    var weight by rememberSaveable { mutableStateOf(initial(values, MeasureType.BODY_WEIGHT, unit.perKg)) }
    var minutes by rememberSaveable { mutableStateOf("30") }
    var activity by rememberSaveable { mutableStateOf(CardioActivity.BRISK_WALK) }
    val kcal = BodyCalc.calories(activity.met, kg(weight, unit), Fmt.parse(minutes))
    Form(padding, "Calculado con el MET medio de cada actividad.") {
        SectionTitle("Actividad")
        ChipRow(CardioActivity.entries, { it == activity }, { it.label }, { activity = it })
        Input("Peso", weight, unit.label) { weight = it }
        Input("Duración", minutes, "min") { minutes = it }
        Result(kcal?.let { "${Fmt.big(it)} kcal" }, "${activity.label}, MET ${Fmt.num(activity.met)}")
    }
}

@Composable
private fun Proportions(padding: PaddingValues, values: Map<MeasureType, Double>) {
    var wrist by rememberSaveable { mutableStateOf("") }
    val ideal = BodyCalc.proportions(Fmt.parse(wrist))
    Form(padding, "Regla clásica basada en el tamaño del esqueleto, no una norma a cumplir.") {
        Input("Contorno de muñeca", wrist, "cm") { wrist = it }
        if (ideal == null) Result(null, "") else {
            SectionTitle("Medidas orientativas")
            ideal.forEach { (type, value) ->
                ListRow(
                    proportionLabel(type),
                    detail = values[type]?.let { "Ahora ${Fmt.num(it, 1)} cm" },
                    trailing = { Text("${Fmt.num(value, 1)} cm", style = MaterialTheme.typography.headlineSmall) },
                )
            }
        }
    }
}

/** Las proporciones no distinguen lado. */
private fun proportionLabel(type: MeasureType): String = when (type) {
    MeasureType.CHEST -> "Pecho"
    MeasureType.THIGH_R -> "Muslo"
    MeasureType.BICEPS_R_FLEXED -> "Bíceps en tensión"
    MeasureType.CALF_R -> "Gemelo"
    MeasureType.FOREARM_R -> "Antebrazo"
    else -> type.label
}
