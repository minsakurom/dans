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
.\gradlew.bat test
.\gradlew.bat lint
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease
```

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
| `feature:home` | `HomeViewModelTest` | 2 |
| `feature:modules` | `ModulesViewModelTest` | 6 |
| `feature:settings` | `SettingsViewModelTest` | 4 |
| `feature:diagnostics` | `DiagnosticsViewModelTest` | 4 |
| **Total** | **13 suites** | **80** |

Los módulos Android ejecutan sus pruebas en variante `debug` y `release`: **135 ejecuciones**,
**0 fallos**, **0 omitidas**.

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
- **ViewModels:** estados, textos exactos, activación/desactivación, fallos de escritura,
  refresco de conectividad y diagnóstico.

## 4. Android Lint

`.\gradlew.bat lint` → **BUILD SUCCESSFUL**, **0 errores**, **19 avisos**.

Los 19 avisos son exclusivamente de versiones más recientes disponibles (`AndroidGradlePluginVersion`,
`GradleDependency`, `NewerVersionAvailable`). Se mantienen las versiones fijadas de forma
deliberada porque Wear Compose 1.7.x exige `compileSdk 37` y AGP 9.1, y el SDK instalado es 36.

Incidencias corregidas durante la validación:

- `MissingPermission` en `AndroidConnectivityMonitor`: se documentó y silenció localmente porque
  todas las llamadas están en `try/catch` y la app declara `ACCESS_NETWORK_STATE`.
- Comprobación `SDK_INT` obsoleta para `longVersionCode` (minSdk 33).
- `local.properties` con ruta Windows sin escapar (`PropertyEscape`).
- Etiqueta redundante en la actividad, reglas de extracción de datos y carpeta `mipmap-anydpi-v26`
  obsoleta con minSdk 33.

## 5. Compilación y APK

| Tarea | Resultado | Artefacto | Tamaño |
| --- | --- | --- | --- |
| `assembleDebug` | Correcto | `app/build/outputs/apk/debug/app-debug.apk` | 31.549.457 bytes |
| `assembleRelease` | Correcto (sin firmar) | `app/build/outputs/apk/release/app-release-unsigned.apk` | 23.496.187 bytes |

Copia instalable de la entrega:

```text
dist/nexo-wear-1.0.0-debug.apk
SHA-256: 5EA32B141687BA8B5A3F1592A106ABA6239F20F2F340597BE4189C10892E056F
```

### Inspección del APK (`aapt2 dump badging`)

```text
package: com.nexo.wear
versionCode: 1
versionName: 1.0.0
minSdkVersion: 33
targetSdkVersion: 36
compileSdkVersion: 36
application-label: NEXO
launchable-activity: com.nexo.wear.MainActivity
uses-feature: android.hardware.type.watch
uses-permission: android.permission.ACCESS_NETWORK_STATE
```

Verificado además en el manifiesto empaquetado:

- `com.google.android.wearable.standalone = true` (funciona sin teléfono).
- `android:allowBackup="false"` + `dataExtractionRules` que excluye todos los dominios.
- `android:usesCleartextTraffic="false"`.
- Solo una actividad exportada (la de lanzamiento, con `MAIN`/`LAUNCHER`).
- **No** contiene el permiso `INTERNET`.
- El permiso `com.nexo.wear.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` es generado por AndroidX
  (nivel de firma, no visible para el usuario).
- Firma verificada con `apksigner`: **APK Signature Scheme v2**, certificado `CN=Android Debug`.
  Es una firma de depuración, no apta para distribución.

## 6. Lista de comprobación solicitada

| Comprobación | Estado | Evidencia |
| --- | --- | --- |
| Compilación sin errores | ✅ | `assembleDebug` y `assembleRelease` correctos |
| Pruebas unitarias | ✅ | 80 pruebas, 135 ejecuciones, 0 fallos |
| Navegación | ⚠️ verificada por compilación y revisión de código | Rutas y `NavHost` conectados; sin prueba instrumentada por falta de dispositivo |
| Persistencia | ✅ | Pruebas con DataStore real (archivo temporal) y reinicio de instancia |
| Registro de módulos | ✅ | Pruebas de validación, duplicados, altas/bajas y ciclo de vida |
| Estado vacío | ✅ | Texto exacto verificado en prueba y ruta de UI sin módulos |
| Manejo de errores | ✅ | Fallos de módulo, almacenamiento, ajustes y diagnóstico cubiertos |
| Funcionamiento sin conexión | ✅ por diseño | Sin permiso `INTERNET`; conectividad opcional y tolerante a fallos |
| APK Wear OS instalable | ✅ generado e inspeccionado | `dist/nexo-wear-1.0.0-debug.apk` |
| Instalación y ejecución en reloj | ❌ no realizada | `adb devices` vacío: no hay reloj ni emulador conectado |

## 7. Incidencias técnicas resueltas

1. **Wear Compose 1.7.2 incompatible con compileSdk 36.** Sus metadatos exigen compileSdk 37 y
   AGP 9.1. Se fijó Wear Compose **1.6.1** (compatible con compileSdk 35/36 y AGP 8.x).
2. **DataStore fallaba al escribir en la JVM de Windows.** `File.renameTo` no reemplaza el archivo
   existente. Se pasó a `OkioStorage` con `FileSystem.SYSTEM`, cuya escritura atómica funciona en
   Android y en la JVM de escritorio. Las pruebas de persistencia usan el código de producción.
3. **Caché de recursos tras renombrar `mipmap-anydpi-v26`.** Una ejecución con `--no-build-cache`
   regeneró los recursos; después `lint` y `assembleRelease` pasaron con caché normal.

## 8. Reproducir

```powershell
$env:JAVA_HOME = 'C:\Users\User\.jdks\temurin-21'
Set-Location 'C:\Users\User\.t3\projects\dans'
.\gradlew.bat test lint assembleDebug assembleRelease
Get-FileHash dist\nexo-wear-1.0.0-debug.apk -Algorithm SHA256
```

> Nota: `test` ejecuta también las variantes `release` de los módulos Android. Para una ejecución
> más rápida durante el desarrollo: `.\gradlew.bat testDebugUnitTest`.
