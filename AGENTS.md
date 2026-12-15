# GuitarChords — contexto y reglas del proyecto

Memoria del proyecto para cualquier chat de OpenCode abierto en
`C:\Users\CARLOS ERNESTO\Desktop\PROGRAMACIÓN\REPOSITORIOS\GuitarChords`.

## Identidad y alcance

- Proyecto **GuitarChords**: acordes y punteos de guitarra para Android y Windows.
- Una sola base de código: Kotlin Multiplatform + Compose Multiplatform.
- Sin cuentas, sin anuncios, sin servidor propio y sin subir datos del usuario.
- Fuente de acordes: API pública de `free-chords.com` (atribución obligatoria).

## Estructura

- `composeApp/src/commonMain`: toda la app (datos, música, interfaz).
- `composeApp/src/androidMain`: `MainActivity`, recursos e icono.
- `composeApp/src/desktopMain`: ventana de Windows.
- `composeApp/src/commonTest`: tests de la lógica musical y de datos.
- `composeApp/build.gradle.kts`: versiones, firma, R8 y empaquetado de escritorio.

## Comandos

```powershell
.\gradlew.bat :composeApp:desktopTest
.\gradlew.bat :composeApp:assembleDebug
.\gradlew.bat :composeApp:assembleRelease
.\gradlew.bat :composeApp:createDistributable
.\gradlew.bat :composeApp:packageReleaseExe
```

- JDK 17, Android SDK 36, build-tools 36.0.0, Gradle 8.14.8, WiX Toolset 3.14 (solo para `packageReleaseExe`).
- APK: `composeApp\build\outputs\apk\release\`.
- Windows: `composeApp\build\compose\binaries\main\app\GuitarChords\`.
- Instalador EXE: `composeApp\build\compose\binaries\main-release\exe\GuitarChords-X.Y.Z.exe`.
- Copias finales: `.APK\GuitarChords-vX.Y.Z.apk` y `.EXE\GuitarChords-windows.zip`.
- CI: `.github/workflows/build.yml` compila y publica todo en cada push a `main` o tag `v*`.

### Aviso: ruta con tildes

`jlink` del JDK 17 corrompe las rutas con tildes al leer su archivo de argumentos, y
`createDistributable` falla con «directory doesn't exist». Para empaquetar Windows hay
que compilar desde una unidad mapeada sin tildes:

```powershell
subst P: "C:\Users\CARLOS ERNESTO\Desktop\PROGRAMACIÓN"
cd P:\REPOSITORIOS\GuitarChords
.\gradlew.bat :composeApp:createDistributable
cd C:\
subst P: /D
```

Los tests y las APK no se ven afectados.

## Convenciones

- Kotlin + Compose Multiplatform + Material 3. Código y textos en español.
- Nada de dependencias nuevas sin justificarlo; la app debe seguir siendo pequeña.
- Toda la lógica musical va en `music/` y debe tener tests en `commonTest`.
- Los datos del usuario se guardan en un JSON con `SongStore`; nunca borrar campos sin
  migrar los datos existentes.
- Los enlaces externos se abren con `openInBrowser` (nunca WebView interno).
- Los colores y el diseño siguen el tema de `ui/theme`: tonos madera, ámbar y oliva.
- La interfaz funciona igual en móvil y en escritorio: nada de tamaños fijos pensados
  solo para una pantalla.

## Cómo trabajar una mejora

1. Lee este archivo y el código afectado.
2. Implementa el cambio mínimo que cumpla lo pedido.
3. Añade o ajusta tests si hay lógica nueva.
4. Ejecuta `desktopTest`, `assembleDebug` y `assembleRelease`.
5. Prueba en el emulador o en Windows cuando el cambio sea visual.
6. Resumen final: qué hiciste, qué archivos tocaste y qué falta probar.

## Publicación

1. Subir `versionCode` y `versionName` en `composeApp/build.gradle.kts`.
2. Actualizar la versión visible en `SettingsScreen.kt` y en `README.md`.
3. Ejecutar tests y builds.
4. Firmar la release con el keystore del proyecto (nunca regenerarlo).
5. Copiar el APK a `.APK\` y la carpeta de Windows comprimida a `.EXE\`.
6. Cada mejora se guarda en local y también en el repositorio de GitHub: tras pasar
   tests y builds, hacer commit, push a `main` y publicar el tag/release `vX.Y.Z` sin
   pedir confirmación adicional.

## Seguridad

- Nunca escribir contraseñas ni claves en el código ni en el repositorio.
- `local.properties` está ignorado por Git.
- No cambiar `applicationId` (`com.supplicaste.guitarchords`) ni la firma.

## Pendiente de probar

- Punteos con la guitarra en mano: validar que los patrones encajan en cada canción.
- Enlaces de YouTube con títulos raros (remixes, directos, versiones en vivo).
- Cejilla en canciones con más de seis acordes distintos.
- Paquete de Windows en un equipo sin JDK instalado.
