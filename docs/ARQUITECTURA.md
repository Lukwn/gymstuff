# gymstuff: arquitectura y convenciones

App Android de registro de entrenos. Kotlin, Jetpack Compose (Material 3), Room, DataStore, Navigation con rutas
tipadas. Un solo módulo (`app`), sin framework de inyección. Datos en el móvil; la red solo se usa para buscar y
descargar versiones de la app y, si el usuario lo conecta, para las copias en su Google Drive. Interfaz en español.

## Mapa

| Paquete | Contenido |
|---|---|
| `domain` | Enums con su etiqueta, fórmulas (`Calc`, `Records`), discos (`Plates`), búsqueda (`Search`, `SearchTerms`) y formato (`Fmt`). Kotlin puro, con tests |
| `data/db` | Entidades, DAO y `AppDatabase` |
| `data/repo` | `SettingsRepo`, `CatalogRepo` (vuelca `assets/exercises.json` con las instrucciones de `assets/instructions_es.json`), `IllustrationRepo` (ilustraciones y las elegidas por el usuario), `WorkoutRepo` (ciclo de vida del entreno), rutinas (`ProgramRepo`; `RoutineFile`: fichero de rutina, sin Android), copias e importación (`ImportPipeline`: descarga e importa por partes, sin Android ni Room) y actualizar la app (`UpdateClient`: consulta y descarga de GitHub, sin Android; `UpdateRepo`: comprueba el APK; `UpdateInstaller`: lo instala; `UpdateReceiver`: resultado; `UpdateNotice`: aviso) y copias en Drive (`DriveClient`: API REST, sin Android; `DriveAuth`: permiso; `DriveRepo`: estado, subida y restauración; `DriveWorker`; `PhotoManifest`) y leer pasos y peso de Health Connect (`HealthRepo`) |
| `data/export` | Exportar el historial: `History` (lo filtrado y sus resúmenes) y un escritor por formato. Kotlin puro salvo `HistoryExport` |
| `timer` | `RestTimer`: cuenta atrás con AlarmManager. `WorkoutNotifier`: una sola notificación fija para el entreno, la cuenta atrás del descanso y el aviso de fin (que suena). `RestService`: servicio en primer plano que solo mueve su barra durante el descanso. `WorkoutNotice`: su contenido, sin Android, con tests. `WeekNotifier`: aviso del resumen semanal |
| `ui/theme`, `ui/components` | Tema y piezas compartidas |
| `ui/nav` | `Routes.kt` (todas las rutas) y `AppNav.kt` (pestañas) |
| `ui/<sección>` | Una carpeta por sección, con su `xxxGraph(nav)` |

## Modelo

- Plan: `Program` → `ProgramDay` → `PlanExercise`.
- Registro: `Workout` → `WorkoutExercise` → `WorkoutSet`. Al empezar se copia el plan: editar la rutina no cambia el pasado.
- Superserie: ejercicios contiguos con el mismo número en `superset`.
- Unidades guardadas: kg, cm, metros, segundos, epoch ms. Se convierten solo al mostrar o leer, con `Fmt`.
- Las fotos no guardan peso: se relacionan por fecha con la pesada más cercana, hasta 7 días (`closestByDate`), así que
  corregir o borrar un peso se refleja solo.
- Las series `Effort.WARMUP` no cuentan para volumen ni récords.
- Las series de un ejercicio con igual `setGroup` cuentan como una (`seriesCount`, `bySeries`); volumen y récords suman todas.
- Referencia: cada ejercicio se compara con una sesión anterior, y `WorkoutRepo.reference` es el único sitio que la decide.
  La automática es la última vez que se hizo, en el entreno que fuera; la
  elegida a mano va en `WorkoutExercise.referenceId` y dura solo ese entreno.
- Comparar con ella: `matchSets` empareja por orden, y los grupos enteros entre sí; `diffs` da la diferencia.
  Una serie nueva se agrupa sola si su equivalente iba agrupada (`continuesGroup`).
- Un lado cada vez: con `Exercise.unilateral` el segundo lado se agrupa aunque no haya referencia; sin marcarlo, solo si
  la referencia iba agrupada. `otherSideNext` lo decide para la pantalla, el descanso y la notificación,
  y `blocks` junta en la lista lo hecho y lo pendiente de cada grupo.
- Con el otro lado pendiente se descansa «entre lados» (`Rests.sides` o el de Ajustes; 0 = sin cuenta atrás), también en
  calentamientos, y en superserie no se salta al otro ejercicio.
- Hay datos reales: todo cambio de esquema sube `AppDatabase.VERSION` con su migración (`AutoMigration`).
- Estadísticas: solo entrenos `DONE`, normalmente a partir de `WorkoutDao.setRows()`.
- Progresión (`domain/Progression.kt`): la sugerencia parte de la misma serie de la sesión de referencia y mira solo esa y
  las anteriores (doble progresión sobre el rango de `Calc.targetReps`). Parón de 14 días repite y de 28 baja. El salto es
  el del ejercicio, el visto en el historial o el de Ajustes (`ui/workout/Advice.kt`).
- Estancado: ni la mejor marca ni el total de las 4 últimas sesiones superan a las 4 anteriores; `ui/home/Common.kt`
  aplica las exclusiones. Volumen semanal por músculo: `muscleWeeks` en `domain/Stats.kt`.
- Un campo personal nuevo en `Exercise` hay que conservarlo en `CatalogRepo.sync` o se borra al actualizar la app.

## Resumen semanal

- `domain/Week.kt` decide y `domain/WeekText.kt` redacta; `WeekRepo` junta los datos y recuerda lo visto. Pantallas en `ui/week`.
- **Comparación:** con la media de hasta 4 semanas anteriores, desde la primera con entrenos o desde la vuelta de un parón
  de 14 días o más. Con menos de 2 semanas solo se enseña lo hecho. Nada posterior a la semana cuenta.
- **Titular:** sale de una nota interna que pondera según el objetivo (`UserGoal`) y que nunca se enseña. El peso corporal no
  entra en ella, solo sale con «Bajar de peso» y nunca en la imagen que se comparte. Sin objetivo se usa el enfoque de salud.
- **Pasos:** historia aparte, con al menos 4 días con datos en la semana; la media de antes pide 2 de las 4 semanas
  anteriores con esos mismos días. No entran en la nota, el titular ni el consejo, ni en la imagen que se comparte. Solo los
  lee la pantalla del resumen: el aviso va en segundo plano, donde Health Connect no deja leer. Sin permiso de historial,
  nada de hace más de 30 días.
- **Historias:** las que no tienen datos se saltan. El consejo es la primera regla que valga, de `WeekTip`.
- **Aviso:** `WeekNotifier`, el primer día de la semana a las 10:00, con alarma inexacta. Con un entreno en marcha espera a que
  acabe; si el resumen ya se ha visto, no sale.
- **Encuesta:** la abre Inicio una vez, si no hay objetivo guardado ni entreno en marcha. Cada respuesta se guarda al tocarla y
  saltarla no cambia nada. Que está hecha y qué semana se ha visto van en las preferencias `week`, fuera de la copia de seguridad.
- `Poster` (`ui/week/StoryKit.kt`) escala la composición para que quepa entera en cualquier móvil.

## Ilustraciones

- **Ficheros:** `assets/illustrations.json` tiene los grupos con sus ilustraciones (`groups`) y la de cada ejercicio del
  catálogo (`exercises`: clave → id). Cada id tiene dos imágenes en `assets/illustrations/`: `<id>.webp` (720 px, ficha) y
  `<id>_s.webp` (180 px, listas), con transparencia. `IllustrationsTest` comprueba que todo cuadra.
- **Qué ejercicios:** solo los que se reconocen por su material (498 de 897). Estiramientos, saltos y abdominales de suelo se
  quedan con el muñeco de músculos, que dice más que un dibujo genérico repetido. `MuscleBadge` lleva los grises y el
  acento de las ilustraciones, porque salen mezclados en las listas.
- **Color:** los grises llevan R = G = B y la pieza de acento va solo en el canal verde. `illustrationMatrix` la tiñe del
  acento sobre fondo neutro (listas) y lo deja todo en grises sobre fondo obi (ficha).
- **Prioridad:** elección de la entrada (día o entreno), foto propia, elección del ejercicio, la del catálogo y, sin
  ninguna, el muñeco de músculos. `Illustrations.NONE` es elegir el muñeco; un id que ya no existe se ignora.
- **Alcances:** `e<id>` el ejercicio en todas partes, `p<id>` un ejercicio de un día y `w<id>` uno de un entreno. Empezar un
  entreno copia `p` a `w`; repetirlo o duplicar un día o una rutina también las copia.
  Por defecto se cambia la del ejercicio, también desde un día o un entreno; `p` y `w` son la excepción que se elige con
  «Solo en este…». Al cambiar la general, si hay filas con otra elegida se pregunta si se cambian o se dejan: nunca se
  borran en silencio.
- **Sin equivalente:** los ejercicios propios e importados que no están en el catálogo no llevan ilustración hasta que el
  usuario la elige; no se adivina por el nombre.
- **Dónde se guardan:** en `filesDir/photos/ilustraciones.json`, no en Room. Está en `photos` porque la copia de seguridad ya
  incluye esa carpeta.
- **Origen:** dibujos propios, renderizados por código a partir de modelos 3D propios. Las proporciones se miraron en fotos de
  fabricantes, sin copiar imágenes, textos ni logos. Las fuentes están fuera del repositorio.

### Discos

- **Ficheros:** 24 ilustraciones tienen además una hoja de capas, `assets/plates/<id>.webp` (cuadro de 720 px) y
  `<id>_s.webp` (180 px), con el índice `assets/plates.json`: grosor de cada disco dibujado (`thickness`, en kg) y por
  escena el peso en vacío (`empty`, `bar`), la capa `base` y los ejes que se cargan, en orden de pintado. El formato de
  cada pieza está en `domain/Plates.kt`; la composición, en `ui/components/PlateArt.kt`.
- **Peso en vacío:** el del ejercicio (`Exercise.barKg`) y, sin él, el de la escena: 20 kg la barra libre (45 lb), 10 la
  corta y la Z (25 lb), 0 multipower, máquinas y remo en T. Con menos peso se dibuja sin discos; si no cuadra, lo más cercano
  por debajo. El disco se elige en la unidad del usuario y se dibuja con el de kg más parecido.
- **Discos del gimnasio:** `platesKg` y `platesLb` en Ajustes (los de 25 kg no van por defecto); los usan los dibujos y la
  calculadora.
- **Qué peso se ve:** en las listas, la serie más pesada del ejercicio (`App.maxWeights`, entrenos `DONE`); en un entreno,
  la más pesada de ese entreno si ya la hay; en el ejercicio en curso, el que se está escribiendo.
- **Al apuntar una serie:** el dibujo va a la izquierda sobre obi (`ExercisePanel`) con los discos del peso del editor (sin
  ilustración, la foto propia o el músculo) y tocarlo cambia la ilustración. La cifra va al lado, sobre el fondo, así el
  dibujo solo se corta contra el borde de la pantalla o el fondo.
- **Origen:** como las ilustraciones; las fuentes están fuera del repositorio.

## Lista de ejercicios

Biblioteca y selección comparten `ExerciseBrowser`: grupos plegables por músculo principal en la misma lista. Dentro de cada
uno, primero lo usado hace menos y después por nombre. Buscando texto, o acotando a una lista (favoritos, recientes...) o a un
músculo, sale todo seguido. El gesto atrás primero vuelve a los grupos, luego los pliega y por último sale. Los grupos
abiertos se guardan en `BrowserVm`.

Se busca siempre en español y en inglés, sea cual sea el idioma de la app: nombre, `nameEn`, `alias` (ejercicios propios),
músculo y material, con los términos de `domain/SearchTerms.kt`, aparte de las etiquetas; un valor nuevo de esos enums
necesita los suyos. Tildes, guiones y espacios no cuentan (`SearchText`). Salen primero los que coinciden por nombre. El
historial y el selector de objetivos usan lo mismo; el historial, solo nombres. «Comparar con» busca por nombre del entreno
y por fecha (`SessionText`).

## Instrucciones de los ejercicios

- `assets/instructions_es.json`: clave del catálogo → pasos, uno por línea. Traducción propia de las de free-exercise-db, que
  siguen en inglés en `exercises.json`; `CatalogTest` comprueba que están todas y con los mismos pasos.
- Con unidades métricas y tuteo. Lo dudoso del original se traduce tal cual: no es una revisión técnica.
- Al actualizar la app se cambian también en los ejercicios editados, salvo que el usuario haya escrito las suyas.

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
- Ejercicio: `key` (clave del catálogo), `name`, `alias` (otros nombres, solo en los propios), `muscle`, `secondary`, `equipment`,
  `target`, `superset`, `note`, `tracks` (`weight`, `reps`, `time`, `distance`), `rests` (`work`, `warmup`, `afterExercise`,
  `sides`) y `unilateral` (solo en los propios).
- `muscle`, `secondary`, `equipment` y `goal` son nombres de los enums de `domain/Enums.kt`.
- `target` es texto como el del plan: "NxA-B". Los descansos van en segundos (1 a 3600; `sides`, de 0 a 3600); sin ellos, los de Ajustes.
- Cada ejercicio se busca por `key` y luego por nombre (sin mayúsculas ni tildes). Si no existe y trae `name` y
  `muscle`, se crea como propio; si no, se omite y se avisa.

## Exportar el historial

Excel, CSV (una fila por serie), JSON, página web y Markdown (resumen para un chat de IA). Los resúmenes solo cuentan
entrenos `DONE`; uno en curso con series se lista marcado. Notas, medidas y notas personales van apagadas por defecto
y no se recuerda la elección.

El JSON es el formato `gymstuff-historial`, versión 1:

    {"format": "gymstuff-historial", "version": 1, "exportedAt", "period": {"from", "to"},
     "units": {"weight": "kg", "distance": "m", "time": "s", "length": "cm"},
     "included": {"workoutNotes", "measures", "personalNotes"},
     "exercises": [{"id", "key", "name", "nameEn", "alias", "muscle", "secondary", "equipment", "category", "note"}],
     "workouts": [{"id", "name", "routine", "status", "startedAt", "finishedAt", "durationSec", "workSets", "volumeKg",
       "note", "exercises": [{"exerciseId", "name", "target", "superset", "note",
         "sets": [{"weightKg", "reps", "timeSec", "distanceM", "effort", "warmup", "group", "completedAt", "note"}]}]}],
     "measures": [{"type", "value", "unit", "measuredAt", "note"}],
     "personalNotes": [{"title", "text", "updatedAt"}]}

- Todas las claves están siempre; `null` = sin dato o no incluido (`measures`, `personalNotes` y las notas).
- Unidades fijas, sin depender de Ajustes. Fechas ISO-8601 con desfase; `from` y `to`, `yyyy-MM-dd`.
- `status`, `effort`, `muscle`, `secondary`, `equipment`, `category` y `type` son nombres de enum. `effort` es `null` en un calentamiento.
- Un cambio incompatible sube `version`.

## Copias en Google Drive

Opcional, en **Más → Copias e importación → Google Drive** (`DriveRoute`, que se puede abrir desde cualquier sitio). Al
terminar cada entreno se sube una copia a la carpeta `gymstuff` del Drive del usuario; la versión de depuración usa
`gymstuff-debug`, porque los dos clientes comparten proyecto y verían las mismas copias.

- **Qué se sube:** un ZIP `gymstuff-yyyyMMdd-HHmmss.zip` con la base, `photos/ilustraciones.json` y `fotos.json`
  (`[{"name", "size"}]`). Las fotos tienen nombre único y no cambian, así que van sueltas en la subcarpeta `fotos`, una
  vez cada una y solo con wifi (trabajo `drive-photos`). No se borran nunca de Drive: las copias antiguas las necesitan.
- **Restaurar:** se descargan el ZIP y las fotos que no estén en el móvil; si faltan en Drive, se pregunta. Un ZIP de Drive
  restaurado a mano como fichero conserva las fotos que ya hay en el móvil.
- **Limpieza:** se quedan las 10 copias más recientes y la última de cada mes; el resto va a la papelera. Solo se listan,
  limpian y borran ficheros marcados con `appProperties` `tipo=copia` (además, `trabajo` y `motivo`).
- **Estado:** `DriveState`, en las SharedPreferences `drive`. `missed` cuenta los entrenos terminados desde la última copia
  subida; con más de 3 se avisa en los resultados y en la pantalla de Drive. Sin notificaciones ni diálogos.
- **Reintentos:** WorkManager (trabajo único `drive`, con red y espera exponencial). Los fallos de red, saturación o
  desconocidos se reintentan; los de permiso, espacio o registro quedan como fallidos. Un reintento no vuelve a subir una
  copia que ya tiene su `trabajo`.
- **Permiso:** `AuthorizationClient` de Google Play Services con el scope `drive.file`, que solo da acceso a los ficheros
  creados por la app. Google guarda y renueva los tokens; la app no guarda credenciales ni usa la librería cliente de Drive.
- **Registro en Google Cloud:** un proyecto con la Drive API activada, público externo y en producción (en «Testing» el
  permiso caduca a los 7 días), con un cliente Android para `dev.appgym` y otro para `dev.appgym.debug`, cada uno con el
  SHA-1 de su clave. Para publicarlo hacen falta la página del repositorio y [`PRIVACIDAD.md`](PRIVACIDAD.md). La app no lleva ningún identificador de cliente. Google borra un cliente que lleve 6 meses sin usarse.

## Salud

**Progreso → Salud** (`HealthRoute`, en `ui/health`) enseña los pasos y el peso que hay en Health Connect, e Inicio un
vistazo (pasos de la semana y último peso) si hay permiso. Solo lee: no escribe allí y no hay segundo plano. En disco solo
quedan los pesos, y solo con «Guardar en Medidas».

- **Health Connect y no Google Fit:** las API de Google Fit se retiran.
- **Pasos:** totales por día sin filtro de origen, para que entren los que cuenta el propio móvil y Health Connect no los
  duplique entre apps. Los días sin datos pueden no venir: se rellenan, y sin datos no es cero.
  Solo suman las apps de la lista de fuentes y prioridad de Health Connect; un permiso dado con `pm grant` no las añade hasta
  abrir esa lista.
- **Pesos:** sin `READ_HEALTH_DATA_HISTORY` solo se puede leer desde 30 días antes del primer permiso y pedir más da error,
  así que se piden los últimos 30 días.
- **Guardar en Medidas:** apagado por defecto. `HealthRepo.saveNew` los guarda al abrir Salud y con el vistazo de Inicio
  (este, los últimos 30 días). Su `importKey` es `health:<paquete>:<hora>`, no el id de Health Connect, que cambia si la otra
  app vuelve a sincronizar. No se repite una clave ni un peso del mismo día que difiera 0,05 kg o menos (`newWeights`). Al
  borrar un peso en Medidas se apunta su descarte (la clave, y día y peso) para que no vuelva. El interruptor y los descartes
  van en las preferencias `health`, fuera de la copia de seguridad.
- **Vistazo de Inicio:** `HealthRepo.glance`, solo en memoria, se relee al volver a Inicio. No pide permisos ni enseña
  errores; si una lectura falla se queda lo anterior.
- **Pesos duplicados:** Google Fit escribe cada peso a su hora y otra vez a las 00:00 locales; `withoutMidnightCopies` quita
  la copia solo si existe la pareja (mismo paquete, día y peso).
- **Origen de los pasos del móvil:** es `android` o un paquete sintético `com.android.healthconnect.phone.*` cuyo sufijo
  cambia con cada dispositivo (`isPhoneOrigin`).

## Actualizar desde la app

**Más → Actualizar gymstuff** consulta la última release del repositorio público (sin token), enseña sus notas,
descarga el APK y lo instala. Nunca se consulta la red sin abrir esa pantalla.

- La descarga va a un temporal y solo se renombra si cuadran el tamaño y el SHA-256 (cuando GitHub lo da). Después el
  APK tiene que ser del mismo paquete, con la versión de la release y un `versionCode` mayor. La firma la exige Android
  al instalar.
- Se guarda en `cacheDir/update`: no entra en ninguna copia de seguridad y, si Android cierra la app al conceder el
  permiso de instalar, al volver no hay que descargarlo otra vez.
- Desde Android 12 se instala con una sesión de `PackageInstaller` y `USER_ACTION_NOT_REQUIRED`. No pregunta porque la
  app se actualiza a sí misma, tiene concedido el permiso de instalar, declara `UPDATE_PACKAGES_WITHOUT_USER_ACTION` y
  su `targetSdk` llega al mínimo de cada Android (29 en el 12, 30 en el 13, 31 en el 14, 33 en el 15, 34 en el 16, 35 en
  el 17). Ese mínimo sube con cada versión: hay que mantener `targetSdk` al día.
- Android puede pedir confirmar igualmente (`STATUS_PENDING_USER_ACTION`; p. ej. dos actualizaciones en menos de 30 s):
  se abre su pantalla cuando la app está delante. En Android 8 a 11 se abre siempre el instalador del sistema.
- Instalar cierra la app, y una app no puede reabrirse sola (en la beta de Android 18 lo hace el sistema; en el 16, no):
  queda una notificación para volver (`UpdateNotice`) o, con un entreno en marcha, la del entreno, que se vuelve a
  publicar con `MY_PACKAGE_REPLACED` igual que la alarma del descanso.
- Sin autenticar, GitHub admite 60 consultas a la hora por IP.
- La versión de depuración es otro paquete (`.debug`), así que no puede instalar el APK publicado.

## Notificación del entreno

- **Plantilla estándar, sin `RemoteViews`:** Android no asciende a Live Update las notificaciones con diseño propio. El
  descanso usa `ProgressStyle` (antes de Android 16, una barra normal) con una barra que se vacía; el título y el color
  dicen si queda descanso (azul) o te has pasado (naranja).
- **Isla:** HyperOS enseña `setShortCriticalText`. Durante el descanso solo lo pone `RestService`: sin él no queda un
  tiempo congelado y el sistema usa el cronómetro.
- **Servicio (`specialUse`):** solo durante el descanso y solo publica con la pantalla encendida. Reloj, alarma y aviso
  no dependen de él: si Android no deja arrancarlo, la barra y ese texto no avanzan y todo lo demás sigue igual.
- **Al soltarla:** `STOP_FOREGROUND_DETACH` hace que Android vuelva a publicar la notificación antigua unos milisegundos
  después. `awaitDetached` espera a eso; sin ello, a veces tapa la nueva y se queda en «Descansando».
- **Para probar la isla** hace falta una imagen de Android 16.1 o posterior: la 16.0 no asciende ninguna. Las alarmas a
  menos de 5 s las retrasa Android, así que un descanso de prueba debe durar más.

## Reglas de código

- Cada pantalla: `@Composable private fun XxxScreen(...)` y, si lee datos, un `ViewModel` en el mismo fichero creado con
  `appViewModel { XxxVm(it.db, id) }`. Los `Flow` pasan a `StateFlow` con `.state(null)` (parámetro de contexto: funciona
  dentro del ViewModel) y se leen con `collectAsStateWithLifecycle()`. `null` = cargando → `Loading()`.
- Toda pantalla usa `Screen(title, onBack, ...)` y aplica el `PaddingValues` recibido como `contentPadding` de su `LazyColumn`.
- Navegar: `nav.navigate(ProgramRoute(id))`; leer: `composable<ProgramRoute> { it.toRoute<ProgramRoute>() }`.
  Tras borrar o guardar, `nav.popBackStack()`.
- Gesto atrás: rutas con `composable` de `ui/nav` (no el de androidx) y pantallas sin ruta con `Subscreen`.
  `BackHandler` solo si de verdad retiene.
- Reutilizar `ui/components` antes de crear nada: `Screen`, `SectionTitle`, `Panel`, `ListRow`, `Stat`, `EmptyState`,
  `ConfirmDialog`, `OverflowMenu`, `Tag`, `NumberStepper`, `ChipRow`, `SwitchRow`, `NoteField`, `RestPickerDialog`,
  `DatePickerSheet`, `TimePickerSheet`, `LineChart`, `BarChart`, `ExerciseBadge` (imagen de un
  ejercicio en las listas; `MuscleBadge` es su reserva), `EditableBadge` (la misma, tocable para cambiarla),
  `PlateArt` (a través de `Illustration`), `PlateChips`, `Subscreen`. De cartel (`Cartel.kt`): `AccentZone`, `BigTitle`,
  `BigNumber`, `CartelPoster`, `Segments`. De la figura (`ui/figure`): `MuscleZone`, `MuscleRoles`, `MuscleBars`.
- Para formularios, `FieldCell`, `TextCell`, `ChoiceSheet` y `MultiChoiceSheet` de `ui/library/ExerciseFields.kt`.
- Colores y tipografía solo de `MaterialTheme` (`MaterialTheme.gym` para esfuerzo, récords y carga por músculo).
  Nada de `Color(0x...)` en pantallas.
- Escrituras que deben sobrevivir a cerrar la pantalla: `context.app.scope`.
- Código y ficheros pequeños, sin capas ni abstracciones de más. Comentarios solo para lo que no se ve en el código.

## Diseño

**Un cartel deportivo**: fondo negro plano (papel en claro), blanco y un solo acento; titulares enormes en mayúsculas en
Sofia Sans Extra Condensed Black (`TitleFont`: `display*`, `headline*`) y texto en Barlow; ilustraciones a sangre y todo
recto. Sin diagonales, esquinas redondas, sombras, degradados ni tarjetas grises: era lo que la hacía parecer poco seria.

- **Un papel por color:** la tinta (`gym.ink`, blanco en oscuro y negro en claro) actúa y marca lo elegido: botones, chip,
  sección activa. El acento **obi** (`gym.obi`, amarillo por defecto; 8 colores de mangastuff más *Fondo de pantalla* en
  Ajustes) es dato: portada, días hechos, progreso, carga y récords; también el icono del lanzador (`LauncherIcon`).
  `gym.data` es el acento cuando va sobre el fondo: en claro se oscurece para que se lea.
- **Una sola zona de acento por pantalla** (`AccentZone`, la ilustración, la figura o la gráfica con `zone = true`), con lo que
  más importa en ella. La única toda a color es la del récord.
- **Las cajas se ven por su filete** de 1 dp (`Rule`, `ruleTop`, `ruleBottom`), no por un gris.
- **Portada** (`CartelPoster`: Inicio, ficha y día): la ilustración a sangre sobre obi y, debajo, el título a lo ancho.
  Texto y dibujo no se pisan.
- **Titulares** con `BigTitle`: reparte el texto en una a tres líneas y usa la letra más grande que cabe.
- **Récord** (`RecordScreen`): la barra cae sobre la tarima y el magnesio sale de donde apoya cada disco; vive por encima de
  las páginas para que el salto de una superserie no lo cierre.
- **Navegación:** cinco palabras abajo (`NavBar` en `AppNav`), con una marca de acento sobre la activa. No sale en las pantallas
  de detalle ni con el teclado abierto.
- **Iconos solo si son el botón** (añadir, menú, cerrar, mover). Las listas de enlaces van con `IndexRow`.
- **Calendario:** el mes en viñetas; hecho, bloque obi; planificado, borde; hoy, marca arriba; elegido, número en tinta.
- **Figura** (`ui/figure`): malla 3D sin cabeza, hombre o mujer, dibujada con OpenGL como las ilustraciones (tintas planas
  y línea). El trabajo va en semáforo, de verde a rojo, según las series y en relación con el músculo que más lleva
  (`loadStep`). En las listas y la elección de músculos, `MuscleBadge` con el acento.
- **Menú contextual:** mantener pulsada una fila (`menu` de `ListRow`, o `ContextMenu` si no lo es) abre las acciones de su
  menú de tres puntos; borrar pide confirmación. Al elegir ejercicios para añadirlos no lo hay.
- **En horizontal** todo tiene que poder usarse: los botones de acción se quedan a la vista.
- **Controles propios** en `ui/components`: `InkButton`, `GhostButton`, `SquareIconButton`, `AppChip`, `AppSwitch`, `AppDialog`,
  `AppMenu` y `appFieldColors`. Los de Material redondean por su cuenta: no usarlos directamente.
- **Series:** un número grande por serie, a la izquierda; un grupo lleva uno solo para todas sus filas, sin filetes entre
  ellas.
- **Límites intactos:** contraste ≥ 4,5 legible en el gimnasio, zonas táctiles de 48 dp o más y colores de esfuerzo
  reconocibles (`gym.effort`). Textos en tuteo, mayúscula solo inicial, sin signos de exclamación. Los estados vacíos
  dicen qué hacer. Borrar datos pide confirmación.

## Propiedad intelectual

GymUp sirvió de referencia funcional. No se copia de ella código, textos, imágenes ni nombres. Los ejercicios salen de
free-exercise-db (Unlicense, solo datos). Las ilustraciones son propias (ver «Ilustraciones») y la figura
parte de una malla de MakeHuman (CC0) con las líneas y los músculos dibujados para la app.

## Compilar

    ./gradlew :app:compileDebugKotlin      # comprobación rápida
    ./gradlew :app:testDebugUnitTest
    ./gradlew :app:assembleDebug
    ./gradlew :app:assembleRelease   # minimizada y firmada con la clave de publicación

## Publicar

La app se actualiza desde las releases de GitHub y depende de que la etiqueta sea `v` + `versionName`, el fichero se
llame `gymstuff-<versión>.apk`, `versionCode` suba y la release no sea borrador ni prerelease. Las notas se ven dentro
de la app, en Markdown sencillo (negritas y listas).

1. Sube `versionCode` y `versionName` en `app/build.gradle.kts`.
2. Pasa los tests, compila la release y copia el APK como `gymstuff-<versión>.apk`.
3. Con el commit ya en `master`: `gh release create v<versión> gymstuff-<versión>.apk --target master --title "gymstuff <versión>" --notes "..."`.
4. Quita los worktrees y las ramas ya fusionados (ver `CLAUDE.md`).

La clave está en `~/.android/gymstuff-release.jks` y sus datos en `gymstuff-release.properties`, junto a ella. Si se pierde
o cambia, Android no deja actualizar: hay que desinstalar. La 0.1.4 y anteriores iban firmadas con la clave de depuración.
