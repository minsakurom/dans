# Informe de pruebas y validación

Fecha de ejecución: **16 de diciembre de 2026**.

## 1. Entorno

| Elemento | Valor |
| --- | --- |
| Sistema | Windows (desarrollo local) |
| JDK | Temurin 21.0.13.1+2 (LTS) |
| Gradle | 8.14.9 (wrapper) |
| Android Gradle Plugin | 8.13.2 |
| Kotlin | 2.2.21 |
| compileSdk / targetSdk | 36 |
| minSdk | 33 |
| Android SDK Build Tools | 36.0.0 |
| adb | 37.0.3 |
| Wear Compose | 1.6.1 (Material 3) |
| Compose BOM | 2025.10.01 |

## 2. Comandos ejecutados

```powershell
$env:JAVA_HOME = 'C:\Users\User\.jdks\temurin-21'
.\gradlew.bat test lint assembleDebug
.\gradlew.bat assembleRelease
```

Tras integrar Nexo Health, ambos comandos finalizaron con `BUILD SUCCESSFUL`. La primera ejecución
incluyó tests debug/release, lint de todos los módulos y APK debug; la segunda generó el APK release
sin firmar.

## 3. Resultado de pruebas unitarias

`.\gradlew.bat test` → **BUILD SUCCESSFUL**. No se omitió ninguna prueba.

| Módulo | Suite | Pruebas |
| --- | --- | --- |
| `core:contracts` | `VersionContractsTest` | 5 |
| `core:contracts` | `ModuleDescriptorValidatorTest` | 6 |
| `core:update` | `UpdateContractsTest` | 8 |
| `core:communication` | `CommunicationContractsTest` | 6 |
| `core:kernel` | `DefaultModuleRegistryTest` | 6 |
| `core:kernel` | `InMemoryErrorLogTest` | 5 |
| `core:kernel` | `DefaultModuleManagerTest` | 16 |
| `core:storage` | `DataStoreStorageTest` | 8 |
| `core:diagnostics` | `DefaultDiagnosticsServiceTest` | 4 |
| `core:navigation` | `NexoNavigationTest` | 4 |
| `feature:modules` | `ModulesViewModelTest` | 6 |
| `feature:options` | `AppInfoViewModelTest` | 2 |
| `feature:settings` | `SettingsViewModelTest` | 4 |
| `feature:diagnostics` | `DiagnosticsViewModelTest` | 4 |
| `modules:health` | `NexoHealthUnitTest` | 4 |
| `modules:health` | `NexoHealthIntegrationTest` | 2 |
| **Total** | **16 suites** | **90** |

Los módulos Android ejecutan sus pruebas en variante `debug` y `release`: **151 ejecuciones**,
**0 fallos**, **0 omitidas**.

Respecto a 1.0.0: se retiró `feature:home` y su `HomeViewModelTest` (2 pruebas), y se añadieron
`NexoNavigationTest` (4 pruebas: portada = `modules`, rutas únicas, `fromRoute`, pantallas
secundarias fuera de la portada), `AppInfoViewModelTest` (2 pruebas para Actualizaciones/Acerca de)
y Nexo Health (6 pruebas únicas: repositorio local, borrado, doble conteo, insights, permisos,
activación/desactivación e aislamiento de otros módulos).

### Qué cubren

- **Contratos:** parseo/comparación de versiones, compatibilidad `major.minor`, validación de
  descriptores (ID, longitudes, capacidades, `minCoreVersion`).
- **Actualizaciones:** checksum SHA-256 válido/inválido, prioridad de fuentes, resultados de
  verificación, preservación de versión activa y validación de artefactos del repositorio privado.
- **Comunicación:** validación de peers, rutas, `contentType`, límite de carga útil, identificador
  de conversación del agente de IA y longitudes.
- **Kernel:** registro (duplicados, rechazos, bajas), gestor (activación/desactivación,
  persistencia, fallos de creación/activación/desactivación/destrucción, aislamiento, cancelación)
  y registro de errores acotado/saneado.
- **Almacenamiento:** valores por defecto, persistencia entre instancias, decisiones por módulo,
  aislamiento de datos entre módulos, validación de claves/valores, estado del archivo.
- **Diagnóstico:** composición de la fotografía, cambio de fuentes, error de refresco y
  recuperación.
- **Navegación:** destinos estables, inicio en la portada de módulos y rutas secundarias.
- **ViewModels:** estados, textos exactos (incluido el mensaje literal de estado vacío),
  activación/desactivación, fallos de escritura, refresco de conectividad, diagnóstico e
  información de la aplicación.

## 4. Android Lint

`.\gradlew.bat lint` → **BUILD SUCCESSFUL**, **0 errores**, **21 avisos**.

Los 21 avisos son exclusivamente de versiones más recientes disponibles (`AndroidGradlePluginVersion`,
`GradleDependency`, `NewerVersionAvailable`). El APK se validó con compileSdk/targetSdk 36 y las
versiones actuales del catálogo; no se cambió el conjunto de dependencias como parte de esta entrega.

Incidencias corregidas durante la validación:

- `MissingPermission` en `AndroidConnectivityMonitor`: se documentó y silenció localmente porque
  todas las llamadas están en `try/catch` y la app declara `ACCESS_NETWORK_STATE`.
- Comprobación `SDK_INT` obsoleta para `longVersionCode` (minSdk 33).
- `local.properties` con ruta Windows sin escapar (`PropertyEscape`).
- Etiqueta redundante en la actividad, reglas de extracción de datos y carpeta `mipmap-anydpi-v26`
  obsoleta con minSdk 33.
- En el rediseño 1.1.0: import explícito de `WindowInsets.union` para el margen superior seguro y
  ajuste del pie fijo a 48 dp de altura táctil mínima.

## 5. Compilación y APK

| Tarea | Resultado | Artefacto | Tamaño |
| --- | --- | --- | --- |
| `assembleDebug` | Correcto | `app/build/outputs/apk/debug/app-debug.apk` | 36.544.043 bytes |
| `assembleRelease` | Correcto (sin firmar) | `app/build/outputs/apk/release/app-release-unsigned.apk` | 27.712.283 bytes |

Copia instalable de la entrega:

```text
dist/nexo-wear-1.1.0-debug.apk
SHA-256: BE2682DE5A70EFAE8AC857CBE97F8D865BEBD737B768195ADC92A922363B30A6
Tamaño: 36.544.043 bytes
```

`dist/SHA256SUMS.txt` coincide con el hash recalculado del APK copiado.

### Inspección del APK (`aapt2 dump badging`)

```text
package: com.nexo.wear
versionCode: 2
versionName: 1.1.0
minSdkVersion: 33
targetSdkVersion: 36
compileSdkVersion: 36
application-label: NEXO
launchable-activity: com.nexo.wear.MainActivity
uses-feature: android.hardware.type.watch
uses-permission: android.permission.ACCESS_NETWORK_STATE
uses-permission: android.permission.BODY_SENSORS
uses-permission: android.permission.ACTIVITY_RECOGNITION
```

Verificado además en el manifiesto empaquetado:

- `com.google.android.wearable.standalone = true` (funciona sin teléfono).
- `android:allowBackup="false"` + `dataExtractionRules` que excluye todos los dominios.
- `android:usesCleartextTraffic="false"`.
- Solo hay una actividad propia exportada (la de lanzamiento, con `MAIN`/`LAUNCHER`). Las
  dependencias de AndroidX aportan además `ProfileInstallReceiver` (release y debug) y
  `androidx.compose.ui.tooling.PreviewActivity` (solo debug).
- **No** contiene el permiso `INTERNET`; Nexo Health procesa los datos en el reloj.
- El permiso `com.nexo.wear.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` es generado por AndroidX
  (nivel de firma, no visible para el usuario).
- Firma verificada con `apksigner`: **APK Signature Scheme v2**, certificado `CN=Android Debug`.
  Es una firma de depuración, no apta para distribución.

## 6. Lista de comprobación solicitada

| Comprobación | Estado | Evidencia |
| --- | --- | --- |
| Compilación sin errores | ✓ | `assembleDebug` y `assembleRelease` correctos |
| Pruebas unitarias | ✓ | 90 pruebas, 151 ejecuciones debug/release, 0 fallos |
| Navegación | ✓ por compilación, pruebas unitarias y revisión de código | Destinos `modules` (inicio), `options`, `settings`, `diagnostics`, `updates`, `about` conectados en `NexoNavHost`; sin prueba instrumentada |
| Persistencia | ✓ | Pruebas con DataStore real (archivo temporal) y reinicio de instancia |
| Registro de módulos | ✓ | Pruebas de validación, duplicados, altas/bajas y ciclo de vida |
| Nexo Health | ✓ por pruebas unitarias y de integración | Módulo registrado y navegable; ciclo activar/desactivar, aislamiento, almacenamiento local, datos ausentes y cálculos cubiertos; sensores/permisos del sistema pendientes de prueba en hardware |
| Estado vacío | ✓ | Texto exacto verificado en prueba y renderizado en la portada sin módulos |
| Manejo de errores | ✓ | Fallos de módulo, almacenamiento, ajustes y diagnóstico cubiertos |
| Funcionamiento sin conexión | ✓ por diseño | Sin permiso `INTERNET`; conectividad opcional y tolerante a fallos |
| APK Wear OS instalable | ✓ generado e inspeccionado | `dist/nexo-wear-1.1.0-debug.apk` |
| Rediseño circular, insets y splash | ✓ parcial: compilación, pruebas y revisión visual en reloj de la build previa; build final pendiente de reinstalar | `WindowInsets.statusBars` unido a 22 dp, título fijo, lista sin auto-centrado con `initialCenterItemIndex = 0`, padding lateral de 16 dp, margen inferior de 48 dp sin pie y pie táctil de 48 dp; splash en `:app` |
| Instalación y ejecución en reloj | ✓ parcial: 1.1.0 instalada y probada en Galaxy Watch 6 Classic SM-R960 (build previa a la última corrección); el APK final no se reinstaló | Ver «Validación manual en dispositivo»; la build previa validó splash, portada, estado vacío y apertura de Opciones |

### Validación manual en dispositivo (SM-R960)

- Se instaló con `adb install -r` una compilación de 1.1.0 (previa a la última corrección de
  presentación) en un Galaxy Watch 6 Classic **SM-R960** (Wear OS 6 / API 36, 480×480, 340 dpi)
  mediante ADB inalámbrico. `dumpsys package` confirmó `versionCode=2` y `versionName=1.1.0`.
- Comprobado visualmente en el reloj:
  - splash con el monograma «N» sobre fondo oscuro;
  - portada con paleta morada oscura y título «Módulos» sin solaparse con la hora del sistema;
  - estado vacío visible completo con el mensaje literal de producto;
  - pie «Más opciones» visible al fondo y operativo: abre la pantalla de Opciones.
- La revisión en dispositivo detectó que la lista de **Opciones** aparecía desplazada al segundo
  elemento y recortaba la primera tarjeta bajo el título (valor inicial por defecto
  `initialCenterItemIndex = 1` de `ScalingLazyColumn`, incluso con `autoCentering = null`).
  Se corrigió en la build final con `initialCenterItemIndex = 0`, padding horizontal de 16 dp y
  margen inferior seguro de 48 dp en listas sin pie fijo.
- No se completó la validación en dispositivo de la build final porque la sesión de revisión se
  cerró a petición del usuario. Queda pendiente reinstalar el APK final y revisar visualmente
  Opciones, Ajustes, Diagnóstico, Actualizaciones y Acerca de, la persistencia de preferencias, el
  gesto de descarte, el arranque en frío, el consumo de batería y la accesibilidad/TalkBack.
  La build final sí está verificada con `test`, `lint`, `assembleDebug`, `assembleRelease`,
  `aapt2` y `apksigner`.

## 7. Incidencias técnicas resueltas

1. **Versiones de Compose/Wear fijadas.** El catálogo de lint identifica versiones más recientes;
   esta integración no actualizó dependencias para limitar el alcance del cambio. Una actualización
   futura debe comprobar compatibilidad con AGP, Kotlin y compileSdk en conjunto.
2. **DataStore fallaba al escribir en la JVM de Windows.** `File.renameTo` no reemplaza el archivo
   existente. Se pasó a `OkioStorage` con `FileSystem.SYSTEM`, cuya escritura atómica funciona en
   Android y en la JVM de escritorio. Las pruebas de persistencia usan el código de producción.
3. **Caché de recursos tras renombrar `mipmap-anydpi-v26`.** Una ejecución con `--no-build-cache`
   regeneró los recursos; después `lint` y `assembleRelease` pasaron con caché normal.
4. **Rediseño 1.1.0: cabecera bajo la barra de estado en 1.0.0.** `NexoScreen` ahora aplica
   `WindowInsets.statusBars.union(WindowInsets(top = 22.dp))` en todas las pantallas; el título
   queda fuera del scroll y el pie «Más opciones» fijo con padding inferior seguro.
5. **Truncamientos en textos largos.** Se acortaron etiquetas, se eliminaron límites de líneas en
   los valores de detalle y el mensaje de estado vacío se muestra completo en la portada sin
   tarjeta contenedora.
6. **Primera tarjeta recortada en Opciones.** `ScalingLazyColumn` centraba inicialmente el segundo
   elemento aunque `autoCentering` fuera `null`. Se fijó `rememberScalingLazyListState(initialCenterItemIndex = 0)`,
   se amplió el padding lateral a 16 dp y se reservó un margen inferior de 48 dp cuando la lista no
   tiene pie fijo, para mantener el contenido dentro del círculo. Verificado en compilación y
   pruebas; pendiente de revisión visual con la build final instalada.

## 8. Reproducir

```powershell
$env:JAVA_HOME = 'C:\Users\User\.jdks\temurin-21'
Set-Location 'C:\Users\User\.t3\projects\dans'
.\gradlew.bat test lint assembleDebug assembleRelease
Get-FileHash dist\nexo-wear-1.1.0-debug.apk -Algorithm SHA256
```

> Nota: `test` ejecuta también las variantes `release` de los módulos Android. Para una ejecución
> más rápida durante el desarrollo: `.\gradlew.bat testDebugUnitTest`.
