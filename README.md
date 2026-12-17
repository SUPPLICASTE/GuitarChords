# GuitarChords

Acordes y punteos para cualquier canción, en Android y Windows. Escribe el nombre de una
canción o pega un enlace de YouTube/Spotify y la app te dice **qué acordes tocar**, si
necesitas **cejilla**, en qué **tonalidad** está y con qué **afinación**, adaptado a tu
**guitarra o ukelele**.

Sin cuentas, sin anuncios y sin subir tus datos a ningún sitio.

## Funciones

- **Buscar**: por nombre («Wonderwall Oasis») o pegando un enlace de YouTube (normal,
  `youtu.be`, Shorts, directos, YouTube Music) o Spotify, aunque venga dentro del texto
  compartido. La app limpia el título, busca varias combinaciones y elige una versión de
  acordes.
- **Instrumento**: guitarra (6 cuerdas) o ukelele (GCEA). Acordes, diagramas, cejilla,
  afinación y patrones de punteo se adaptan al instrumento elegido.
- **Acordes**: tonalidad estimada, **cejilla recomendada** con la tonalidad resultante,
  **afinación** aconsejada (estándar, Drop D o Eb), acordes transpuestos, diagramas de
  cada acorde y ritmos de rasgueo sugeridos.
- **Punteo**: patrones de arpegio (básico, descendente, Travis, vals) dibujados en
  tablatura sobre los acordes de la canción, más un enlace a la tablatura completa.
- **Exportar MusicXML**: guarda la canción abierta como partitura MusicXML 4.0
  (`.musicxml`) con tablatura para guitarra o ukelele, acordes con su diagrama, la
  letra alineada bajo los acordes y el patrón de punteo elegido (incluido Vals en
  3/4; compás manual 4/4, 3/4 o 6/8). Respeta la cejilla y la afinación (estándar,
  Drop D o Eb), las repeticiones (`x2`, `(4x)`, `%`) y añade tempo, créditos y la
  atribución de la fuente. En Android también se comparte con otras apps y, desde
  Guardadas, se exportan todas las canciones de una vez a una carpeta; en Windows
  se elige el destino con el diálogo de archivo.
- **Hoja manual**: si ninguna fuente tiene la canción, se crea una hoja local
  pegando la letra y los acordes; se guarda en el dispositivo y se abre sin conexión.
- **Historial**: canciones abiertas sin repetidos; si una canción se busca varias veces,
  cuenta y aparece una sola vez. En la búsqueda también salen las últimas canciones.
- **Guardadas**: todas las canciones que guardes, con su tonalidad y su cejilla. Se
  pueden abrir al instante o eliminar.
- **Resumen mensual**: cuántas canciones distintas pediste cada mes, artistas distintos,
  días activos, la canción más pedida y las guardadas nuevas. Aviso al abrir la app
  cuando cambia el mes.
- **Ajustes**: instrumento, tema claro u oscuro, borrar historial y fuente de los acordes.

Todo se guarda en el propio dispositivo en un archivo JSON; no hay servidor propio.

## Fuente de los acordes

La primera búsqueda se hace en la API pública y gratuita de
[free-chords.com](https://www.free-chords.com). Si esa biblioteca no tiene la canción,
la app prueba automáticamente con [LaCuerda.net](https://acordes.lacuerda.net),
[AcordesWeb](https://acordesweb.com), [GuitareTab](https://www.guitaretab.com) y, como
último recurso, [ChordU](https://chordu.com). ChordU genera una hoja de acordes para
cada vídeo de YouTube, así que un enlace de YouTube puede abrirse aunque no exista una
tablatura escrita en las otras fuentes. Si ninguna la tiene, siempre queda la hoja manual.

La app pide cada canción cuando la abres, no descarga catálogos completos y enlaza
siempre a la página original. Los acordes y la letra pertenecen a sus autores y a las
comunidades que los publican; se muestran para uso personal.

El **punteo** son patrones de arpegio sobre los acordes de la canción: es una ayuda para
acompañar con los dedos, no la transcripción exacta del riff. Para el riff exacto, la app
ofrece el enlace a la tablatura de la fuente.

## Cómo se calcula

- **Tonalidad**: se prueban las 24 tonalidades y se puntúa el encaje de los acordes en la
  escala, con peso para el acorde de tónica.
- **Cejilla**: se prueban los trastes 0 a 7, se transpone la canción y se elige el traste
  con menos cejillas y acordes más cómodos.
- **Afinación**: estándar por defecto; Drop D cuando la canción está en Re y Eb si la
  cejilla queda muy alta.
- **Diagramas**: biblioteca de formas abiertas más formas móviles con cejilla, así que
  casi cualquier acorde tiene diagrama.

## Estructura

```
composeApp/src/
├── commonMain/kotlin/com/supplicaste/guitarchords/
│   ├── App.kt                 # Navegación y estructura
│   ├── data/
│   │   ├── ChordsApi.kt       # Free-chords, fuentes externas y metadatos oEmbed
│   │   ├── ExternalChords.kt  # LaCuerda, AcordesWeb, GuitareTab y ChordU: búsqueda y hojas
│   │   ├── MediaLinks.kt      # Enlaces de YouTube/Spotify y limpieza de títulos
│   │   └── SongStore.kt       # Guardadas, historial único, resumen mensual (JSON)
│   ├── music/
│   │   ├── Instrument.kt      # Guitarra y ukelele: cuerdas y afinación
│   │   ├── Chords.kt          # Nombres, calidades y transposición
│   │   ├── ChordShapes.kt     # Formas de acorde y cejillas por instrumento
│   │   ├── SongAnalysis.kt    # Tonalidad, cejilla y afinación
│   │   ├── Picking.kt         # Patrones de punteo y tablatura
│   │   ├── MusicXml.kt        # Exportación a MusicXML 4.0
│   │   └── Sheet.kt           # Hoja de acordes y plan de la canción
│   ├── ui/
│   │   ├── AppState.kt
│   │   ├── components/        # Diagramas y tarjetas
│   │   ├── screens/           # Buscar, canción, guardadas, resumen, ajustes
│   │   └── theme/
│   ├── util/CivilDate.kt      # Fechas sin dependencias externas
│   └── platform/              # Enlaces, carpeta de datos, hora
├── androidMain/               # MainActivity y recursos
├── desktopMain/               # Ventana de Windows
└── commonTest/                # Tests de la lógica musical y de datos
```

## Compilar

Requisitos: JDK 17 y Android SDK 36.

```powershell
# Tests de la lógica
.\gradlew.bat :composeApp:desktopTest

# Comprobar que las cinco fuentes de acordes siguen respondiendo (necesita red)
.\gradlew.bat :composeApp:desktopTest -Psmoke=true --tests "*SourceSmokeTest*"

# APK de depuración
.\gradlew.bat :composeApp:assembleDebug

# APK de release (firmada si hay local.properties)
.\gradlew.bat :composeApp:assembleRelease

# App de Windows (carpeta portable con GuitarChords.exe)
.\gradlew.bat :composeApp:createDistributable

# Instalador EXE de Windows (requiere WiX Toolset 3.14 en el PATH)
.\gradlew.bat :composeApp:packageReleaseExe
```

La versión de Windows queda en
`composeApp\build\compose\binaries\main\app\GuitarChords\`, el instalador en
`composeApp\build\compose\binaries\main-release\exe\GuitarChords-1.7.0.exe` y el APK en
`composeApp\build\outputs\apk\`.

El flujo de GitHub Actions (`.github/workflows/build.yml`) ejecuta todos estos pasos
(tests, APK, instalador EXE, ZIP y artefactos) en cada push a `main` o tag `v*`.

Cada lunes, el flujo `.github/workflows/sources.yml` comprueba que free-chords.com,
LaCuerda.net, AcordesWeb, GuitareTab y ChordU siguen devolviendo acordes. Si alguna
cambia su HTML, el test falla y se abre un aviso en el repositorio.

### Si la carpeta del proyecto tiene tildes

`jlink` (JDK 17) lee su archivo de argumentos con la codificación de Windows y rompe las
rutas con tildes, así que `createDistributable` falla con «directory doesn't exist». Los
tests y las APK funcionan igual; solo afecta al paquete de Windows. Solución: compilar
desde una unidad mapeada sin tildes.

```powershell
subst P: "C:\Users\CARLOS ERNESTO\Desktop\PROGRAMACIÓN"
cd P:\REPOSITORIOS\GuitarChords
.\gradlew.bat :composeApp:createDistributable
cd C:\
subst P: /D
```

## Versión

1.7.0 — MusicXML más completo: letra alineada bajo cada acorde, repeticiones (`x2`,
`(4x)`, `x2`…`x9` y `%` para duplicar), cejilla y transposición escritas en el tono
que suena, afinaciones estándar, Drop D y Eb, barras de cejilla en los diagramas,
tempo, créditos y atribución de la fuente. Se elige el patrón de punteo y el compás
(automático, 4/4, 3/4 o 6/8), las partituras se pueden compartir con otras apps en
Android y exportar todas las canciones guardadas a una carpeta. Nueva fuente
GuitareTab y hojas manuales locales cuando ninguna fuente tiene la canción. Mejor
limpieza de títulos de YouTube (emojis, hashtags, directos, acústicos, remaster…).

1.6.0 — exporta la canción abierta a MusicXML 4.0 (`.musicxml`): una parte de
tablatura para guitarra o ukelele con un compás por acorde, el patrón de punteo, los
símbolos de acorde con su diagrama, las secciones y la letra. Se guarda donde elija el
usuario con el selector de documentos de Android o el diálogo de archivo de Windows.

1.5.0 — diagramas para acordes poco habituales: semidisminuidos (F#m7b5), sextas y
sextas con novena (C6, C6/9), novenas (C9, Am9), séptimas con cuarta (A7sus4, A7(4)),
disminuidos con séptima (Bdim7) y aumentados (Eaug), tanto en guitarra como en ukelele.
La búsqueda, las hojas guardadas y la caché de sesión tienen ahora tests automáticos,
y un flujo semanal comprueba que las cuatro fuentes de acordes siguen respondiendo.

1.4.0 — puedes subir o bajar el tono de cualquier canción y fijar la cejilla a mano sin
salir de la hoja; los acordes, los diagramas y el tono se recalculan al momento. Las
hojas guardan su notación (bemoles o sostenidos), el botón «Pegar» trae el enlace del
portapapeles y las hojas ya abiertas se reutilizan durante la sesión.

1.3.0 — entiende los acordes en notación española (DO, REm, SIb, SOL#) que usan muchas
hojas de AcordesWeb y LaCuerda, así que esas canciones ya muestran diagramas, cejilla,
transposición y punteo. Las canciones guardadas incluyen una copia del texto y se abren
sin conexión. Si un vídeo de YouTube no tiene acordes generados, la app lo explica y
ofrece abrir el vídeo. Además, las líneas de letra ya no se confunden con acordes por
empezar por una nota.

1.2.0 — si free-chords.com no tiene la canción, la búsqueda continúa en LaCuerda.net,
AcordesWeb y ChordU. Los enlaces de YouTube usan además la hoja generada por ChordU a
partir del propio vídeo, de modo que se puede intentar tocar cualquier canción del
vídeo aunque no esté en las bibliotecas escritas.

1.1.1 — comprueba que la canción y el artista del enlace coincidan con los acordes
encontrados; si free-chords no tiene esa versión, lo indica en lugar de mostrar otra
canción con el mismo título.

1.1.0 — detección de todos los enlaces de YouTube, selector de instrumento
(guitarra/ukelele), historial sin canciones repetidas y pantalla de historial.

1.0.0 — primera versión con búsqueda, acordes, cejilla, afinación, punteo, guardadas y
resumen mensual.
