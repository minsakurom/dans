# NEXO PHONE

## Arquitectura

La aplicación Android del teléfono vive en `:phone:app`, con namespace Kotlin `com.nexo.phone`. Reutiliza los contratos JVM públicos de `:core:contracts`, `:core:communication`, `:core:update` y `:core:sync`. No instancia el `ModuleManager` del reloj ni reutiliza las pantallas Wear Compose.

El identificador instalado de la app del teléfono es `com.nexo.wear`, igual que la aplicación Wear OS. Wear OS Data Layer exige que las aplicaciones emparejadas compartan nombre de paquete y certificado de firma; el namespace interno del teléfono puede ser diferente. `debug` solo enlaza con una versión del reloj firmada con el mismo debug keystore. `release` debe compilarse con las mismas variables `NEXO_KEYSTORE_*` para ambos APK.

## Datos y privacidad

`core:sync` define un protocolo versionado y resúmenes remotos acotados. No serializa historial de salud, almacenamiento de módulos, credenciales ni errores internos. Las acciones remotas requieren una petición en vivo; la app no deja comandos de activación pendientes para ejecutarlos después.

Health Connect es una fuente local del teléfono y solo se consulta después de que el usuario autorice los permisos de lectura solicitados. El resumen agrega pasos y distancia del día para evitar contar dos veces fuentes de datos acumulativas, y muestra la procedencia de la medición cardíaca más reciente cuando existe. NEXO PHONE no sincroniza salud con el reloj.

Permisos declarados: `READ_STEPS`, `READ_DISTANCE` y `READ_HEART_RATE`. No se solicitan permisos de escritura, lectura en segundo plano ni historial extendido; las funciones disponibles se mantienen aunque se concedan permisos parciales.

## Límites de 1.0.0

- La instalación y transferencia de APK al reloj requieren un contrato de transferencia por bloques y no están disponibles mediante mensajes RPC.
- No hay un catálogo remoto configurado; el centro de actualizaciones informa esa situación.
- Una caché de último estado debe presentarse como desactualizada y nunca como conexión viva.
- Wear OS Data Layer puede usar servicios de Google para el enrutamiento; no debe considerarse un canal exclusivamente Bluetooth.

## Compilación

```powershell
.\gradlew.bat :phone:app:testDebugUnitTest :phone:app:lintDebug :phone:app:assembleDebug
```

APK de depuración: `phone/app/build/outputs/apk/debug/app-debug.apk`.
Configuración: Kotlin `2.2.21`, Android Gradle Plugin `8.13.2`, `minSdk 28`, `compileSdk/targetSdk 36`, Compose BOM `2025.10.01`, Health Connect `1.1.0` y Play Services Wearable `20.0.1`.
## Instalación mediante ADB

Con depuración USB activa en un teléfono Android:

```powershell
adb install -r .\phone\app\build\outputs\apk\debug\app-debug.apk
```

Para probar Wear OS Data Layer, instala también el APK debug del reloj construido en esta misma máquina; ambos deben estar firmados con el mismo debug keystore. Un APK release requiere configurar `NEXO_KEYSTORE_PATH`, `NEXO_KEYSTORE_PASSWORD`, `NEXO_KEY_ALIAS` y `NEXO_KEY_PASSWORD` antes de compilar ambos proyectos.
El panel de salud agrega pasos por día durante los últimos 14 días y compara los dos periodos semanales más recientes. Muestra cuántos días tuvieron registros para que los días sin datos no se interpreten como mediciones reales de cero.

## APK preliminar disponible

Archivo: `dist/nexo-phone-1.0.0-preliminary-debug.apk` (versión de desarrollo, paquete `com.nexo.wear`). SHA-256: `45B5253597A3503730A1B33B0B6E285898A51B55E7113719810922B877FF5BF4`.

Esta preliminar compila y se instala. La interfaz aún no solicita el snapshot al reloj ni refleja cambios remotos de módulos; el transporte está integrado en el build, pero falta enlazar sus llamadas en la UI. La transferencia de APKs al reloj y el catálogo de actualizaciones también siguen pendientes.
