<img src="assets/icon.svg" width="64" height="64" alt="NEXO">

# NEXO

Aplicación base modular para Wear OS, escrita en **Kotlin + Jetpack Compose for Wear OS**.
Esta primera fase entrega la plataforma sobre la que se integrarán los módulos y servicios
futuros: navegación, gestión de módulos, almacenamiento local, ajustes y diagnóstico.

- **Paquete:** `com.nexo.wear`
- **Versión:** `1.0.0` (versionCode `1`)
- **Plataforma:** Wear OS 6 / One UI 8 Watch (probado en compilación con API 36)
- **minSdk:** 33 · **targetSdk / compileSdk:** 36
- **APK instalable:** [`dist/nexo-wear-1.0.0-debug.apk`](dist/nexo-wear-1.0.0-debug.apk)

## Funciones de esta fase

| Pantalla | Contenido |
| --- | --- |
| **Inicio** | Estado general, versión de la app y del núcleo, número de módulos instalados/activos/con fallo y accesos a las secciones. |
| **Módulos** | Módulos instalados y disponibles, activación/desactivación persistida, información de cada módulo y estado vacío. |
| **Ajustes** | Información de la aplicación, versión instalada, conectividad y preferencias persistidas (vibración, búsqueda de actualizaciones, registro de diagnóstico). |
| **Diagnóstico** | Estado general, núcleo, almacenamiento, registro de módulos, servicios previstos y errores recientes saneados. |

Estado vacío de módulos (texto exacto):

> No tienes módulos instalados. Explora las futuras actualizaciones de NEXO para ampliar sus capacidades.

La app **funciona sin conexión** y **sin teléfono**. No descarga ni ejecuta código dinámico.

## Estructura del proyecto

```text
.
├── app/                     # Aplicación Wear: contenedor manual de dependencias y navegación
├── core/
│   ├── contracts/           # Contratos estables (Kotlin/JVM, sin Android)
│   ├── update/              # Contratos del sistema de actualizaciones (sin implementación)
│   ├── communication/       # Contratos de comunicación (sin implementación)
│   ├── kernel/              # Registro y gestor de módulos, registro de errores
│   ├── storage/             # DataStore: preferencias, decisiones y almacenamiento por módulo
│   ├── diagnostics/         # Proveedores Android y servicio de diagnóstico
│   ├── designsystem/        # Tema y componentes Compose reutilizables
│   └── navigation/          # Destinos y abstracción de navegación
├── feature/
│   ├── home/                # Pantalla de inicio
│   ├── modules/             # Gestor de módulos
│   ├── settings/            # Ajustes
│   └── diagnostics/         # Diagnóstico
├── build-logic/             # Plugins de convención (AGP, Kotlin, Compose)
├── gradle/libs.versions.toml
├── docs/                    # Arquitectura, interfaces, pruebas, límites y hoja de ruta
└── dist/                    # APK preparado para instalar
```

Regla de dependencias: `feature/*` y `app` dependen de `core/*`; ningún `core/*` depende de
`feature/*` ni de `app`. Los contratos no dependen de Android.

Más detalle en [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Requisitos

- **JDK 17 o superior** (la entrega se compiló y probó con Temurin 21).
- **Android SDK** con `platforms;android-36` y `build-tools;36.0.0`.
- `local.properties` con `sdk.dir` apuntando al SDK (no se versiona).
- No hace falta instalar Gradle: se usa el wrapper incluido (Gradle 8.14.9).

## Compilar

En Windows (PowerShell):

```powershell
$env:JAVA_HOME = 'C:\ruta\al\jdk-21'
.\gradlew.bat assembleDebug
```

En macOS/Linux:

```bash
export JAVA_HOME=/ruta/al/jdk-21
./gradlew assembleDebug
```

Tareas útiles:

```bash
./gradlew test            # pruebas unitarias de todos los módulos
./gradlew lint            # Android Lint (debe terminar sin errores)
./gradlew assembleDebug   # APK de depuración firmado con la clave de debug
./gradlew assembleRelease # APK de release (sin firmar si no hay keystore configurado)
```

El APK de depuración queda en `app/build/outputs/apk/debug/app-debug.apk` y la copia de esta
entrega en `dist/nexo-wear-1.0.0-debug.apk`.

### Firma de release (opcional)

El repositorio no contiene credenciales ni keystores. Para firmar un release, definir variables
de entorno antes de compilar:

```powershell
$env:NEXO_KEYSTORE_PATH = 'C:\ruta\nexo-release.jks'
$env:NEXO_KEYSTORE_PASSWORD = '...'
$env:NEXO_KEY_ALIAS = 'nexo'
$env:NEXO_KEY_PASSWORD = '...'
.\gradlew.bat assembleRelease
```

Si no se configuran, `assembleRelease` genera un APK **sin firmar**; el APK instalable de esta
entrega es el de depuración.

## Instalar en el reloj con ADB

1. En el reloj: **Ajustes → Sistema → Información → Números de compilación** (tocar 7 veces),
   luego **Ajustes → Desarrollo → Depuración ADB**.
2. Conectar por USB (si el reloj lo permite) o por Wi-Fi:

```bash
# Inalámbrico: el reloj y el PC deben estar en la misma red.
# En el reloj: Ajustes → Desarrollo → Depuración inalámbrica → Emparejar con código.
adb pair 192.168.1.50:37000     # IP:puerto y código que muestra el reloj
adb connect 192.168.1.50:5555   # IP:puerto de "Depuración inalámbrica"
adb devices                     # debe aparecer el reloj como "device"
```

3. Instalar y abrir:

```bash
adb install -r dist/nexo-wear-1.0.0-debug.apk
adb shell am start -n com.nexo.wear/.MainActivity
```

Para desinstalar: `adb uninstall com.nexo.wear`.

### Verificación del APK

```text
Archivo:  dist/nexo-wear-1.0.0-debug.apk
SHA-256:  5EA32B141687BA8B5A3F1592A106ABA6239F20F2F340597BE4189C10892E056F
Tamaño:   31.549.457 bytes
```

El archivo `dist/SHA256SUMS.txt` contiene el hash en formato `sha256sum`. En Windows:

```powershell
Get-FileHash dist\nexo-wear-1.0.0-debug.apk -Algorithm SHA256
```

## Pruebas

```bash
./gradlew test
```

Resultado de esta entrega: **80 pruebas unitarias (135 ejecuciones debug+release), 0 fallos**.
Ver [docs/TEST_REPORT.md](docs/TEST_REPORT.md) para el detalle por módulo y las comprobaciones
realizadas.

## Documentación

- [Arquitectura y decisiones](docs/ARCHITECTURE.md)
- [Contratos e interfaces](docs/INTERFACES.md)
- [Informe de pruebas](docs/TEST_REPORT.md)
- [Limitaciones conocidas](docs/LIMITATIONS.md)
- [Hoja de ruta](docs/ROADMAP.md)

## Alcance de esta entrega

Es una **base**: no incluye módulos funcionales externos, app de teléfono, app web, servidores,
catálogo remoto, sincronización ni agente de IA. El sistema de actualizaciones y la capa de
comunicación existen únicamente como **contratos** preparados para las siguientes fases. Ver
[docs/LIMITATIONS.md](docs/LIMITATIONS.md).
