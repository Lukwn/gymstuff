# gymstuff: arquitectura y convenciones

App Android de registro de entrenos. Kotlin, Jetpack Compose (Material 3), Room, DataStore, Navigation con rutas
tipadas. Un solo módulo (`app`), sin framework de inyección. Datos solo en el móvil. Interfaz en español.

## Mapa

| Paquete | Contenido |
|---|---|
| `domain` | Enums con su etiqueta, fórmulas (`Calc`, `Records`) y formato (`Fmt`). Kotlin puro, con tests |
| `data/db` | Entidades, DAO y `AppDatabase` |
| `data/repo` | `SettingsRepo`, `CatalogRepo` (vuelca `assets/exercises.json`), `WorkoutRepo` (ciclo de vida del entreno), rutinas (`ProgramRepo`; `RoutineFile`: fichero de rutina, sin Android), copias e importación (`ImportPipeline`: descarga e importa por partes, sin Android ni Room) |
| `timer` | `RestTimer`: cuenta atrás con AlarmManager y notificación |
| `ui/theme`, `ui/components` | Tema y piezas compartidas |
| `ui/nav` | `Routes.kt` (todas las rutas) y `AppNav.kt` (pestañas) |
| `ui/<sección>` | Una carpeta por sección, con su `xxxGraph(nav)` |

## Modelo

- Plan: `Program` → `ProgramDay` → `PlanExercise`.
- Registro: `Workout` → `WorkoutExercise` → `WorkoutSet`. Al empezar se copia el plan: editar la rutina no cambia el pasado.
- Superserie: ejercicios contiguos con el mismo número en `superset`.
- Unidades guardadas: kg, cm, metros, segundos, epoch ms. Se convierten solo al mostrar o leer, con `Fmt`.
- Las series `Effort.WARMUP` no cuentan para volumen ni récords.
- Las series de un ejercicio con igual `setGroup` cuentan como una (`seriesCount`, `bySeries`); volumen y récords suman todas.
- Hay datos reales: todo cambio de esquema sube `AppDatabase.VERSION` con su migración (`AutoMigration`).
- Estadísticas: solo entrenos `DONE`, normalmente a partir de `WorkoutDao.setRows()`.

## Fichero de rutina

JSON para importar y compartir rutinas. Las plantillas de `assets/programs.json` son la lista de `routines` sin envoltorio.

    {"format": "gymstuff-rutina", "version": 1, "routines": [{
      "name": "Torso", "goal": "HYPERTROPHY",
      "days": [{"name": "Día A", "exercises": [
        {"key": "Pushups", "name": "Flexiones", "target": "3x8-12", "superset": 1},
        {"name": "Remo en mi máquina", "muscle": "LATS", "secondary": ["BICEPS"], "equipment": "MACHINE",
         "target": "3x10", "superset": 1, "rests": {"work": 120}}
      ]}]
    }]}

- Rutina: `name`, `description`, `goal`, `days`. Día: `name`, `note`, `exercises`.
- Ejercicio: `key` (clave del catálogo), `name`, `muscle`, `secondary`, `equipment`, `target`, `superset`, `note`,
  `tracks` (`weight`, `reps`, `time`, `distance`) y `rests` (`work`, `warmup`, `afterExercise`).
- `muscle`, `secondary`, `equipment` y `goal` son nombres de los enums de `domain/Enums.kt`.
- `target` es texto como el del plan: "NxA-B". Los descansos van en segundos (1 a 3600); sin ellos, los de Ajustes.
- Cada ejercicio se busca por `key` y luego por nombre (sin mayúsculas ni tildes). Si no existe y trae `name` y
  `muscle`, se crea como propio; si no, se omite y se avisa.

## Reglas de código

- Cada pantalla: `@Composable private fun XxxScreen(...)` y, si lee datos, un `ViewModel` en el mismo fichero creado con
  `appViewModel { XxxVm(it.db, id) }`. Los `Flow` pasan a `StateFlow` con `.state(null)` (parámetro de contexto: funciona
  dentro del ViewModel) y se leen con `collectAsStateWithLifecycle()`. `null` = cargando → `Loading()`.
- Toda pantalla usa `Screen(title, onBack, ...)` y aplica el `PaddingValues` recibido como `contentPadding` de su `LazyColumn`.
- Navegar: `nav.navigate(ProgramRoute(id))`; leer: `composable<ProgramRoute> { it.toRoute<ProgramRoute>() }`.
  Tras borrar o guardar, `nav.popBackStack()`.
- Reutilizar `ui/components` antes de crear nada: `Screen`, `SectionTitle`, `Panel`, `ListRow`, `Stat`, `EmptyState`,
  `ConfirmDialog`, `OverflowMenu`, `Tag`, `NumberStepper`, `ChipRow`, `SwitchRow`, `NoteField`, `RestPickerDialog`,
  `DatePickerSheet`, `TimePickerSheet`, `LineChart`, `BarChart`, `MuscleMap`, `MuscleBadge`.
- Colores y tipografía solo de `MaterialTheme` (`MaterialTheme.gym` para esfuerzo y récords). Nada de `Color(0x...)` en pantallas.
- Escrituras que deben sobrevivir a cerrar la pantalla: `context.app.scope`.
- Código y ficheros pequeños, sin capas ni abstracciones de más. Comentarios solo para lo que no se ve en el código.

## Diseño

Estética de **viñetas** hermana de mangastuff: superficies neutras puras de tinta y papel (`#0B0B0B` / `#171717` / `#232323`
en oscuro; `#FAFAFA` / `#EFEFEF` / `#E2E2E2` en claro), esquinas rectas (`0 dp`) y cortes en diagonal separados por surcos
de 5 dp (`Seam`), sin sombras ni cristal. Titulares y cifras grandes en Barlow Condensed (`display*`, `headline*`), texto
en Barlow.

- **Un papel por color:** la tinta (`MaterialTheme.gym.ink`, blanco en oscuro y negro en claro) actúa en botones
  principales (`Empezar`, `Guardar serie`, `Resultados`). El acento **obi** (`MaterialTheme.gym.obi`, amarillo `#FFD21F`
  por defecto; 8 colores de mangastuff más *Fondo de pantalla* en Ajustes) marca portada, días hechos, pestaña activa y
  el icono del lanzador (`LauncherIcon` con un `activity-alias` por color, kanji 力 blanco arriba y negro en la faja).
- **Navegación:** muesca lateral derecha integrada (`SideRail` en `AppNav`) con cinco iconos geométricos derechos, tallada
  en diagonal a la altura del pulgar; `LocalRailInset` reserva margen interior en las viñetas de las secciones principales
  sin cortar las superficies a sangre. Desaparece en pantallas de detalle.
- **Iconos antes que texto redundante:** donde un icono sea inequívoco (navegación lateral, cambiar de entreno, reloj de
  duración/descanso, añadir en calendario, categorías de ficha, filtro), sustituye etiquetas repetitivas; las acciones
  principales y contadores ambiguos mantienen su verbo o unidad.
- **Límites intactos:** contraste ≥ 4,5 legible en el gimnasio, zonas táctiles de 48 dp o más, colores de esfuerzo
  reconocibles (`MaterialTheme.gym.effort`) y sin tarjetas dentro de tarjetas. Textos en tuteo, mayúscula solo inicial,
  sin signos de exclamación. Los estados vacíos dicen qué hacer. Borrar datos pide confirmación.

## Propiedad intelectual

GymUp sirvió de referencia funcional. No se copia de ella código, textos, imágenes ni nombres. Los ejercicios salen de
free-exercise-db (Unlicense, solo datos) y los dibujos son propios.

## Compilar

    ./gradlew :app:compileDebugKotlin      # comprobación rápida
    ./gradlew :app:testDebugUnitTest
    ./gradlew :app:assembleDebug
    ./gradlew :app:assembleRelease   # minimizada y firmada con la clave de publicación

## Publicar

Obtainium lee las versiones publicadas en GitHub. El repositorio es privado: en el móvil hace falta un token de solo lectura.

1. Sube `versionCode` y `versionName` en `app/build.gradle.kts`. La etiqueta debe ser `v` + `versionName`.
2. Pasa los tests, compila la release y copia el APK como `gymstuff-<versión>.apk`.
3. Con el commit ya en `master`: `gh release create v<versión> gymstuff-<versión>.apk --target master --title "gymstuff <versión>" --notes "..."`.

La clave está en `~/.android/gymstuff-release.jks` y sus datos en `gymstuff-release.properties`, junto a ella. Si se pierde
o cambia, Android no deja actualizar: hay que desinstalar. La 0.1.4 y anteriores iban firmadas con la clave de depuración.
