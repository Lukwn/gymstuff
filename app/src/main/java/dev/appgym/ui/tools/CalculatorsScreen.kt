package dev.appgym.ui.tools

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.repo.AppSettings
import dev.appgym.domain.Activity
import dev.appgym.domain.BodyCalc
import dev.appgym.domain.Calc
import dev.appgym.domain.CardioActivity
import dev.appgym.domain.Fmt
import dev.appgym.domain.MeasureType
import dev.appgym.domain.PlateLoad
import dev.appgym.domain.Sex
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.enumOrNull
import dev.appgym.domain.perSideText
import dev.appgym.ui.body.DecimalField
import dev.appgym.ui.components.AccentZone
import dev.appgym.ui.components.BigNumber
import dev.appgym.ui.components.BigTitle
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.PlateChips
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.Subscreen
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private class CalculatorsVm(val app: App) : ViewModel() {
    /** Última medida de cada tipo; la consulta llega de la más reciente a la más antigua. */
    val latest = app.db.body().measures()
        .map { all -> all.groupBy { it.type }.mapValues { it.value.first().value } }
        .state(null)
}

private enum class Calculator(val label: String, val detail: String) {
    ONE_REP_MAX("1RM", "Máximo a una repetición y porcentajes"),
    PLATES("Discos", "Qué poner a cada lado de la barra"),
    BMI("IMC", "Relación entre peso y altura"),
    ENERGY("Gasto diario", "Metabolismo basal y actividad"),
    BODY_FAT("Grasa corporal", "A partir de perímetros"),
    HEART("Pulso", "Frecuencia máxima y zonas"),
    CALORIES("Calorías quemadas", "Según actividad y duración"),
    PROPORTIONS("Proporciones", "Medidas orientativas según tu muñeca"),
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
                    Calculator.PLATES -> Plates(padding, settings) { size ->
                        vm.app.scope.launch { vm.app.settings.update { it.togglePlate(weight, size) } }
                    }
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
                items(Calculator.entries) { item ->
                    ListRow(
                        item.label,
                        detail = item.detail,
                        trailing = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null) },
                        onClick = { open = item },
                    )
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

private const val MISSING = "Completa los datos con valores realistas para ver el resultado."

/** Resultado principal; sin datos suficientes muestra qué falta. */
@Composable
private fun Result(value: String?, label: String, unit: String = "", missing: String = MISSING) {
    AccentZone(Modifier.semantics(mergeDescendants = true) {}) {
        BigNumber(value ?: "—", unit = if (value == null) "" else unit)
        Text(if (value == null) missing else label, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
    }
}

private fun initial(values: Map<MeasureType, Double>, type: MeasureType, factor: Double = 1.0): String =
    values[type]?.let { Fmt.num(it * factor, 1) }.orEmpty()

private fun kg(text: String, unit: WeightUnit): Double? = Fmt.parse(text)?.let { Fmt.toKg(it, unit) }

private fun prefs(context: Context) = context.getSharedPreferences("calculators", Context.MODE_PRIVATE)

/** Sexo y edad no son medidas: se recuerdan aparte. El estado va separado porque el resultado se pinta antes que los datos. */
@Composable
private fun rememberSex(): MutableState<Sex> {
    val context = LocalContext.current
    return remember { mutableStateOf(enumOrNull<Sex>(prefs(context).getString("sex", null)) ?: Sex.MALE) }
}

@Composable
private fun SexInput(sex: MutableState<Sex>) {
    val context = LocalContext.current
    ChipRow(Sex.entries, { it == sex.value }, { it.label }, {
        sex.value = it
        prefs(context).edit { putString("sex", it.name) }
    }, Modifier.padding(top = 8.dp))
}

@Composable
private fun rememberAge(): MutableState<String> {
    val context = LocalContext.current
    return remember { mutableStateOf(prefs(context).getString("age", "").orEmpty()) }
}

@Composable
private fun AgeInput(age: MutableState<String>) {
    val context = LocalContext.current
    Input("Edad", age.value, "años") {
        age.value = it
        prefs(context).edit { putString("age", it) }
    }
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
        Result(max?.let { Fmt.num(it, 1) }, "1RM estimado", unit.label)
        Input("Peso levantado", weight, unit.label) { weight = it }
        Input("Repeticiones (1 a 15)", reps, null) { reps = it }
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

@Composable
private fun Plates(padding: PaddingValues, settings: AppSettings, onToggle: (Double) -> Unit) {
    val unit = settings.weightUnit
    val bars = if (unit == WeightUnit.KG) listOf(20.0, 15.0, 10.0) else listOf(45.0, 35.0, 15.0)
    var target by rememberSaveable { mutableStateOf("") }
    var bar by rememberSaveable { mutableStateOf(bars.first()) }
    val available = settings.plates()
    val goal = Fmt.parse(target)
    val load = BodyCalc.plates(goal, bar, available)

    Form(padding, "Se reparte la misma carga a cada lado, sin contar cierres.") {
        PlatesResult(goal, bar, load, unit)
        Input("Peso objetivo", target, unit.label) { target = it }
        SectionTitle("Barra")
        ChipRow(bars, { it == bar }, { "${Fmt.num(it)} ${unit.label}" }, { bar = it })
        SectionTitle("Discos de tu gimnasio")
        PlateChips(unit, available, onToggle)
    }
}

@Composable
private fun PlatesResult(goal: Double?, bar: Double, load: PlateLoad?, unit: WeightUnit) {
    if (goal != null && goal < bar) Result(null, "", missing = "El objetivo pesa menos que la barra.")
    else if (load == null) Result(null, "")
    else {
        AccentZone(Modifier.semantics(mergeDescendants = true) {}) {
            BigTitle(perSideText(load.perSide), maxHeight = 130.dp, cap = 118.dp)
            Text("Por cada lado, en ${unit.label}", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
            Text("Total ${Fmt.num(load.total)} ${unit.label}", style = MaterialTheme.typography.titleMedium)
        }
        if (!load.exact) Text(
            "No se puede cuadrar con estos discos. Lo más cercano por debajo es " +
                "${Fmt.num(load.total)} ${unit.label}: faltan ${Fmt.num(load.missing)} ${unit.label}.",
            Modifier.padding(horizontal = Gutter, vertical = 12.dp),
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun Bmi(padding: PaddingValues, values: Map<MeasureType, Double>, unit: WeightUnit) {
    var weight by rememberSaveable { mutableStateOf(initial(values, MeasureType.BODY_WEIGHT, unit.perKg)) }
    var height by rememberSaveable { mutableStateOf(initial(values, MeasureType.HEIGHT)) }
    val bmi = BodyCalc.bmi(kg(weight, unit), Fmt.parse(height))
    Form(padding, "El IMC no distingue músculo de grasa.") {
        Result(bmi?.let { Fmt.num(it, 1) }, bmi?.let { BodyCalc.bmiCategory(it) }.orEmpty())
        Input("Peso", weight, unit.label) { weight = it }
        Input("Altura", height, "cm") { height = it }
    }
}

@Composable
private fun Energy(padding: PaddingValues, values: Map<MeasureType, Double>, unit: WeightUnit) {
    var weight by rememberSaveable { mutableStateOf(initial(values, MeasureType.BODY_WEIGHT, unit.perKg)) }
    var height by rememberSaveable { mutableStateOf(initial(values, MeasureType.HEIGHT)) }
    var activity by rememberSaveable { mutableStateOf(Activity.MODERATE) }
    Form(padding, "Fórmula de Mifflin-St Jeor multiplicada por tu nivel de actividad.") {
        val sex = rememberSex()
        val age = rememberAge()
        val bmr = BodyCalc.bmr(sex.value, kg(weight, unit), Fmt.parse(height), age.value.toIntOrNull())
        Result(bmr?.let { Fmt.big(it * activity.factor) }, "Gasto diario", "kcal")
        if (bmr != null) ListRow(
            "Metabolismo basal",
            trailing = { Text("${Fmt.big(bmr)} kcal", style = MaterialTheme.typography.headlineSmall) },
        )
        SexInput(sex)
        AgeInput(age)
        Input("Peso", weight, unit.label) { weight = it }
        Input("Altura", height, "cm") { height = it }
        SectionTitle("Actividad")
        ChipRow(Activity.entries, { it == activity }, { it.label }, { activity = it })
    }
}

@Composable
private fun BodyFat(padding: PaddingValues, values: Map<MeasureType, Double>) {
    var height by rememberSaveable { mutableStateOf(initial(values, MeasureType.HEIGHT)) }
    var neck by rememberSaveable { mutableStateOf(initial(values, MeasureType.NECK)) }
    var waist by rememberSaveable { mutableStateOf(initial(values, MeasureType.WAIST)) }
    var hips by rememberSaveable { mutableStateOf(initial(values, MeasureType.HIPS)) }
    Form(padding, "Método de la Marina de EE. UU. Mide sin apretar la cinta.") {
        val sex = rememberSex()
        val fat = BodyCalc.bodyFat(sex.value, Fmt.parse(height), Fmt.parse(neck), Fmt.parse(waist), Fmt.parse(hips))
        Result(fat?.let { Fmt.num(it, 1) }, "Grasa corporal", "%")
        SexInput(sex)
        Input("Altura", height, "cm") { height = it }
        Input("Cuello", neck, "cm") { neck = it }
        Input("Cintura", waist, "cm") { waist = it }
        if (sex.value == Sex.FEMALE) Input("Cadera", hips, "cm") { hips = it }
    }
}

@Composable
private fun Heart(padding: PaddingValues) {
    Form(padding, "Frecuencia máxima calculada como 208 − 0,7 × edad.") {
        val input = rememberAge()
        val age = input.value.toIntOrNull()
        Result(BodyCalc.maxHeartRate(age)?.let { "$it" }, "Frecuencia máxima", "ppm")
        AgeInput(input)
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
        Result(kcal?.let { Fmt.big(it) }, "${activity.label}, MET ${Fmt.num(activity.met)}", "kcal")
        SectionTitle("Actividad")
        ChipRow(CardioActivity.entries, { it == activity }, { it.label }, { activity = it })
        Input("Peso", weight, unit.label) { weight = it }
        Input("Duración", minutes, "min") { minutes = it }
    }
}

@Composable
private fun Proportions(padding: PaddingValues, values: Map<MeasureType, Double>) {
    var wrist by rememberSaveable { mutableStateOf("") }
    val ideal = BodyCalc.proportions(Fmt.parse(wrist))
    Form(padding, "Regla clásica basada en el tamaño del esqueleto, no una norma a cumplir.") {
        // Sin medida, el resultado va arriba como en las demás; con ella, la lista sale debajo.
        if (ideal == null) Result(null, "")
        Input("Contorno de muñeca", wrist, "cm") { wrist = it }
        if (ideal != null) {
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
