<p align="center">
  <img src="docs/icon.svg" width="112" height="112" alt="gymstuff logo" />
</p>

<h1 align="center">gymstuff</h1>

<p align="center">
  App <strong>Android nativa</strong> para registrar entrenos de fuerza y progreso corporal, con los <strong>datos en el móvil</strong> y sin cuentas propias ni suscripciones, con estética de <strong>cartel deportivo</strong> hermana de <strong>mangastuff</strong>.
</p>

<p align="center">
  <a href="https://github.com/Lukwn/gymstuff/releases/latest">
    <img src="https://img.shields.io/badge/Release-v0.12.0-FFD21F?labelColor=171717" alt="Latest Release" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(Kotlin)-3DDC84?logo=android&logoColor=white" alt="Android 8.0+ Kotlin" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20%C2%B7%20M3-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose Material 3" />
  <img src="https://img.shields.io/badge/Datos-en%20el%20m%C3%B3vil%20(Room)-171717?logo=sqlite&logoColor=white" alt="Datos en el móvil con Room" />
</p>

<p align="center">
  <a href="#características">Características</a> ·
  <a href="#arquitectura">Arquitectura</a> ·
  <a href="#instalación">Instalación</a> ·
  <a href="#desarrollo-local">Desarrollo local</a> ·
  <a href="#publicación">Publicación</a>
</p>

---

## Características

### Entrenamiento y progresión
- **Registro rápido de series:** peso, repeticiones, tiempo y/o distancia con incrementos configurables, selector de esfuerzo (*Calentamiento*, *Bajo*, *Medio*, *Alto*, *Máximo*), series agrupadas (p. ej. trabajo unilateral) y superseries con salto automático opcional.
- **Progresión sugerida y comparación en vivo:** compara cada serie con su equivalente de la última sesión y sugiere el siguiente paso por doble progresión sobre el rango objetivo (repitiendo tras 14 días de parón y bajando tras 28).
- **Descansos y notificación fija:** cuenta atrás automática configurable (entre series, tras calentamiento y al cambiar de ejercicio) con `AlarmManager` exacto, sonido/vibración y una sola notificación fija —compatible con *Live Updates* en Android 16— que dice cuánto queda, o cuánto te has pasado, con una barra que se vacía y el peso que toca.
- **Inicio contextual:** calendario mensual con los días entrenados, sugerencia automática de la siguiente sesión de tu rutina activa y resumen del periodo con mapa muscular.

### Rutinas y catálogo de ejercicios
- **Catálogo integrado de 897 ejercicios en español, con su técnica paso a paso:** basado en los datos de *free-exercise-db* (Unlicense), con búsqueda en español e inglés y filtros por músculo, equipo y categoría, además de ejercicios propios con foto, músculos, mecánica, técnica y notas. Se presentan en grupos plegables por músculo.
- **Rutinas flexibles y plantillas:** 5 plantillas listas para empezar (*Cuerpo completo*, *Torso y pierna*, *Empuje, tirón y pierna*, *Fuerza 5×5* y *En casa con mancuernas*), días y ejercicios reordenables, objetivos por ejercicio (`NxA-B`), superseries y descansos propios.
- **Intercambio de rutinas en JSON (`gymstuff-rutina`):** importa y comparte rutinas en un formato abierto y legible; editar una rutina nunca modifica el historial pasado.

### Progreso, cuerpo y herramientas
- **Estadísticas y alertas de estancamiento:** volumen semanal, gráficas por periodo (volumen, entrenos, duración y series), evolución y 1RM estimado por ejercicio, y avisos de ejercicios *sin mejorar* cuando las últimas 4 sesiones no superan a las 4 anteriores.
- **Resumen semanal:** historias que comparan la semana con tu media reciente según tu objetivo (fuerza, hipertrofia, bajar de peso o salud), con un consejo para la siguiente y una imagen para compartir.
- **Pasos y peso de Health Connect (opcional):** los pasos de la semana y la evolución del peso que guardan Google Fit u otras apps compatibles, con un vistazo en Inicio y los pasos en el resumen semanal. Si quieres, los pesos se guardan en Medidas. No escribe en Health Connect.
- **Mapa muscular 3D interactivo:** figura anatómica 3D ilustrada (hombre o mujer, girable arrastrando) que colorea cada músculo en semáforo según su carga relativa en la sesión o en la semana.
- **Seguimiento corporal:** medidas corporales, fotos de progreso con el peso de esos días, objetivos y notas personales.
- **Herramientas integradas:** cronómetro con vueltas, temporizador de intervalos y **8 calculadoras** (*1RM*, *Discos por lado*, *IMC*, *Gasto diario*, *Grasa corporal*, *Pulso y zonas*, *Calorías quemadas* y *Proporciones*).

### Datos locales, copias y exportación
- **Privacidad:** los datos viven en SQLite (Room) y DataStore en el móvil, sin servidor propio ni telemetría. La app se conecta a GitHub cuando abres **Más → Actualizar gymstuff**, para buscar y descargar versiones, y a Google Drive solo si lo conectas.
- **Copias en Google Drive (opcional):** al terminar cada entreno se guarda una copia en la carpeta `gymstuff` de tu Drive, con reintento en segundo plano, y se restaura desde la app. Las fotos suben solo con wifi y la app solo ve los ficheros que crea ella.
- **Copias de seguridad en `.zip`:** copias manuales, guardado/restauración en cualquier carpeta o nube del sistema y copia automática al terminar cada entreno (conserva las 5 últimas).
- **Exportación en 5 formatos:** Excel (`.xlsx`), CSV, JSON (`gymstuff-historial`), página web HTML y **Markdown** pensado para pegar o compartir directamente con un chat de IA.
- **Importación desde GymUp:** importa todo tu historial desde una o varias copias de seguridad de GymUp ordenándolas por fecha.

### Diseño («Cartel deportivo»)
- **Tinta, papel y una sola zona de acento:** superficies neutras de alto contraste en modo claro y oscuro, todo recto, filetes de `1 dp`, titulares enormes en *Sofia Sans Extra Condensed* y texto en *Barlow*.
- **Navegación con palabras:** cinco secciones en una franja inferior y gesto atrás predictivo nativo.
- **Color e icono personalizables:** 8 colores *obi* compartidos con *mangastuff* más *Fondo de pantalla* (Android 12+), que actualizan también el icono del lanzador con el kanji **力**.

---

## Arquitectura

```mermaid
flowchart LR
    subgraph UI["Interfaz · Jetpack Compose (Material 3)"]
        NAV["AppNav + NavBar<br/>(Rutas tipadas)"]
        SCREENS["Inicio · Rutinas · Ejercicios<br/>Entreno · Progreso · Cuerpo · Más"]
    end

    subgraph CORE["Núcleo y repositorios"]
        DOM["domain/<br/>(Kotlin puro · Progresión · Cálculos · Stats)"]
        REPO["data/repo/<br/>(Workout · Program · Catalog · Backup · Drive · GymUp)"]
        EXP["data/export/<br/>(XLSX · CSV · JSON · HTML · Markdown)"]
        TMR["timer/<br/>(RestTimer · WorkoutNotifier · AlarmManager)"]
    end

    DRIVE["Google Drive<br/>(Opcional · drive.file)"]

    subgraph LOCAL["Almacenamiento local (dispositivo)"]
        ROOM["Room / SQLite<br/>(AppDatabase v3 · AutoMigration)"]
        DS["DataStore<br/>(Preferencias)"]
        ASSETS["assets/<br/>(exercises.json · programs.json)"]
    end

    NAV --> SCREENS
    SCREENS --> DOM
    SCREENS --> REPO
    SCREENS --> EXP
    SCREENS --> TMR
    REPO --> ROOM
    REPO --> DS
    REPO --> ASSETS
    REPO -. copias .-> DRIVE
    EXP --> ROOM
    TMR --> ROOM
```

## Estructura del repositorio

| Carpeta | Descripción |
| :--- | :--- |
| [`app/src/main/java/dev/appgym/domain/`](app/src/main/java/dev/appgym/domain/) | Lógica de negocio en Kotlin puro: enums, fórmulas (`Calc`, `BodyCalc`), progresión, comparación de series, estadísticas y mapeo de GymUp. |
| [`app/src/main/java/dev/appgym/data/`](app/src/main/java/dev/appgym/data/) | Base de datos Room (`db/`), repositorios, copias `.zip` en el móvil y en Drive e importación (`repo/`) y exportación del historial en 5 formatos (`export/`). |
| [`app/src/main/java/dev/appgym/timer/`](app/src/main/java/dev/appgym/timer/) | Cuenta atrás de descanso con `AlarmManager` y notificación fija del entreno (`WorkoutNotifier`). |
| [`app/src/main/java/dev/appgym/ui/`](app/src/main/java/dev/appgym/ui/) | Pantallas en Jetpack Compose agrupadas por sección (`home`, `programs`, `library`, `workout`, `body`, `tools`, `settings`), `nav/`, `theme/` y `components/`. |
| [`app/src/main/assets/`](app/src/main/assets/) | Catálogo integrado ([`exercises.json`](app/src/main/assets/exercises.json), 897 ejercicios) y plantillas de rutinas ([`programs.json`](app/src/main/assets/programs.json)). |
| [`app/schemas/`](app/schemas/) | Esquemas JSON exportados por Room para las migraciones automáticas (`AutoMigration`). |
| [`app/src/test/`](app/src/test/) | Tests unitarios de cálculos, progresión, estadísticas, exportación, rutinas e importación. |
| [`tools/`](tools/) | Script [`build_catalog.py`](tools/build_catalog.py) y fuentes de traducción/mapeo para regenerar `exercises.json`. |
| [`docs/`](docs/) | Documentación interna ([`docs/ARQUITECTURA.md`](docs/ARQUITECTURA.md)), icono y licencias de tipografía ([`docs/OFL-Barlow.txt`](docs/OFL-Barlow.txt), [`docs/OFL-SofiaSans.txt`](docs/OFL-SofiaSans.txt)). |

---

## Instalación

### Instalación rápida
1. Descarga `gymstuff-<versión>.apk` desde la última versión en [**GitHub Releases**](https://github.com/Lukwn/gymstuff/releases/latest) e instálalo en tu móvil Android (`minSdk 26`, Android 8.0 o superior).
2. A partir de ahí, actualiza desde **Más → Actualizar gymstuff**, sin cuenta ni token: el repositorio es público. La primera vez, Android pide permitir que gymstuff instale apps desconocidas. Desde Android 12, las siguientes se instalan sin pedir confirmación, salvo que Android decida preguntar. La 0.3.0 y las anteriores no tienen este botón, así que la primera versión que lo trae hay que instalarla a mano (o con Obtainium una última vez).
3. *(Opcional)* Si migras desde GymUp, importa tus datos desde **Más → Copias e importación → Importar de GymUp**.
4. Revisa en **Más → Ajustes → Descanso** que las notificaciones y las alarmas exactas estén permitidas para recibir el aviso puntual al acabar cada descanso.

---

## Desarrollo local

Requisitos: **JDK 17+** (o el JBR de Android Studio) y **Android SDK 37** (`targetSdk 36`, `minSdk 26`).

### Compilación y tests
```powershell
.\gradlew.bat :app:compileDebugKotlin   # comprobación rápida
.\gradlew.bat :app:testDebugUnitTest    # tests unitarios
.\gradlew.bat :app:assembleDebug        # APK debug (sufijo .debug, coexiste con release)
.\gradlew.bat :app:assembleRelease      # APK release minimizado y firmado
```

Los APK se generan en:
- `app/build/outputs/apk/release/app-release.apk`
- `app/build/outputs/apk/debug/app-debug.apk`

### Firma de Release
La clave de publicación vive fuera del repositorio en `~/.android/gymstuff-release.jks`, junto con `~/.android/gymstuff-release.properties`:

```properties
storeFile=C:/Users/<usuario>/.android/gymstuff-release.jks
keyAlias=<alias>
password=<contraseña>
```

> Sin este fichero, `:app:assembleRelease` genera un APK sin firmar que Android no permitirá instalar. Conserva la clave: si se pierde o cambia, Android obliga a desinstalar antes de actualizar.

### Regenerar el catálogo de ejercicios
Si actualizas `tools/free-exercise-db.json`, los ficheros `tools/names_es_*.json` o `tools/gymup_ids.json`:

```powershell
python tools/build_catalog.py
```

---

## Publicación

Las versiones se distribuyen en **GitHub Releases**, desde donde las descarga la propia app:

1. Sube `versionCode` y `versionName` en [`app/build.gradle.kts`](app/build.gradle.kts). La etiqueta debe seguir el formato `v<versionName>`.
2. Ejecuta los tests, compila la release y copia el APK como `gymstuff-<versión>.apk`:
   ```powershell
   .\gradlew.bat :app:testDebugUnitTest :app:assembleRelease
   Copy-Item app/build/outputs/apk/release/app-release.apk gymstuff-<versión>.apk
   ```
3. Con el commit ya en `master`, publica la release:
   ```powershell
   gh release create v<versión> gymstuff-<versión>.apk --target master --title "gymstuff <versión>" --notes "..."
   ```

La app busca la etiqueta `v<versionName>` y el fichero `gymstuff-<versión>.apk`, y solo instala si `versionCode` ha subido. La release no puede quedar como borrador ni prerelease. Las notas se ven dentro de la app.

---

<sub>Arquitectura, modelo de datos, formatos JSON y convenciones internas en <a href="docs/ARQUITECTURA.md"><code>docs/ARQUITECTURA.md</code></a>. Datos de ejercicios procedentes de <a href="https://github.com/yuhonas/free-exercise-db">free-exercise-db</a> (Unlicense) y tipografías Barlow (<a href="docs/OFL-Barlow.txt">OFL</a>) y Sofia Sans (<a href="docs/OFL-SofiaSans.txt">OFL</a>).</sub>
