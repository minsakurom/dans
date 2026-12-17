<img src="assets/icon.svg" width="64" height="64" alt="NEXO">

# NEXO

La aplicación Android complementaria se encuentra en `:phone:app`. Consulta [docs/PHONE_APP.md](docs/PHONE_APP.md) para su arquitectura, requisitos de firma compartida, privacidad e instalación.

Aplicación base modular para Wear OS, escrita en **Kotlin + Jetpack Compose for Wear OS**.
Esta entrega incluye la plataforma sobre la que se integrarán los módulos y servicios futuros
(navegación, gestión de módulos, almacenamiento local, ajustes y diagnóstico) y el rediseño de
interfaz **1.1.0**: splash de marca, portada de módulos, opciones en pantalla aparte y paleta morada
oscura.

- **Paquete:** `com.nexo.wear`
- **Versión:** `1.1.0` (versionCode `2`)
- **Plataforma:** Wear OS 6 / One UI 8 Watch (compilado con API 36)
- **minSdk:** 33 · **targetSdk / compileSdk:** 36
- **APK instalable:** [`dist/nexo-wear-1.1.0-debug.apk`](dist/nexo-wear-1.1.0-debug.apk)

## Funciones de esta entrega

| Pantalla | Contenido |
| --- | --- |
| **Splash** | Monograma «N» de NEXO sobre fondo oscuro, breve, sin textos de verificación; transición a la portada. |
| **Módulos (portada)** | Lista de módulos instalados y disponibles, activación/desactivación persistida y estado vacío si no queda ningún módulo registrado. Al fondo, siempre visible y discreto: «Más opciones». |
| **Opciones** | Único acceso a Ajustes, Diagnóstico, Actualizaciones y Acerca de. |
| **Ajustes** | Información de la aplicación, conectividad y preferencias persistidas (vibración, comprobación de actualizaciones, registro de diagnóstico local). |
| **Diagnóstico** | Estado general, núcleo, almacenamiento, registro de módulos, servicios previstos, errores recientes saneados y actualización manual. |
| **Nexo Health** | Módulo integrado `nexo.health` 1.0.0: panel de actividad y frecuencia cardíaca, historial local, insights descriptivos y preferencias. Los datos solo se muestran cuando Health Services los entrega. |
| **Actualizaciones** | Información honesta de la versión instalada y del canal; la comprobación aún no está disponible (solo existe el contrato). |
| **Acerca de** | Monograma, versión de la app y del núcleo, API de módulos, paquete y tipo de compilación. |

Estado vacío de módulos (texto exacto):

> No tienes módulos instalados. Explora las futuras actualizaciones de NEXO para ampliar sus capacidades.

El APK incluye Nexo Health, por lo que normalmente aparece en esta lista; el estado vacío se conserva para el caso en que no haya módulos registrados.

### Rediseño de interfaz 1.1.0

- **Paleta morada/malva/violeta** sobre negro con matiz violeta (`#0B0712`), sin blanco puro ni
  fondos claros; acento lavanda (`#CBA6FF`). El icono de lanzador conserva el monograma «N» con el
  nuevo color de acento.
- **Jerarquía limpia en pantalla circular (480×480 / 340 dpi):** título fijo con inset de la barra de
  estado del sistema más margen superior seguro, lista `ScalingLazyColumn` con padding lateral seguro
  y pie fijo al fondo para «Más opciones».
- **Sin truncamientos:** etiquetas cortas y textos de detalle sin límite de líneas; los mensajes
  largos (estado vacío, errores) se muestran completos.
- **Navegación:** inicio en `modules`; `options` concentra ajustes, diagnóstico, actualizaciones y
  acerca de. El splash se gestiona en `:app` antes del `NavHost`.
- Los contratos, el núcleo, el almacenamiento DataStore y el diagnóstico no cambian en esta versión:
  el rediseño afecta solo a la presentación (`designsystem`, features, navegación y composición de
  `:app`).

La app **funciona sin conexión** y **sin teléfono**. Health Services requiere permisos en tiempo de ejecución para cada tipo de dato; la lectura pasiva depende de las capacidades y datos disponibles en el reloj. No se envían datos de salud a servidores ni se descarga código dinámico.

### Nexo Health 1.0.0

El módulo está compilado dentro de NEXO y aparece en el administrador como **Nexo Health**. Permite abrir el panel, activar/desactivar el módulo y consultar sus secciones de frecuencia cardíaca, actividad, historial, Health Insights y configuración. Usa Health Services de Wear OS (`MeasureClient` y `PassiveMonitoringClient`), solicita `BODY_SENSORS` y `ACTIVITY_RECOGNITION` bajo demanda y guarda los datos en el almacenamiento aislado del módulo. No usa Health Connect, red ni servicios en la nube en esta versión. La disponibilidad de cada métrica varía según permisos, sensor y soporte del dispositivo.

## Estructura del proyecto

```text
.
├── app/                     # Aplicación Wear: contenedor manual, splash, navegación y tema
├── core/
│   ├── contracts/           # Contratos estables (Kotlin/JVM, sin Android)
│   ├── update/              # Contratos del sistema de actualizaciones (sin implementación)
│   ├── communication/       # Contratos de comunicación (sin implementación)
│   ├── kernel/              # Registro y gestor de módulos, registro de errores
│   ├── storage/             # DataStore: preferencias, decisiones y almacenamiento por módulo
│   ├── diagnostics/         # Proveedores Android y servicio de diagnóstico
│   ├── designsystem/        # Tema morado y componentes Compose reutilizables
│   └── navigation/          # Destinos y abstracción de navegación
├── feature/
│   ├── modules/             # Portada: lista de módulos (inicio)
│   ├── options/             # Hub de opciones, actualizaciones y acerca de
│   ├── settings/            # Ajustes
│   └── diagnostics/         # Diagnóstico
├── build-logic/             # Plugins de convención (AGP, Kotlin, Compose)
├── gradle/libs.versions.toml
├── docs/                    # Arquitectura, interfaces, pruebas, límites y hoja de ruta
└── dist/                    # APK preparado para instalar
```

El módulo funcional incluido reside en `modules/health/`; es una biblioteca interna empaquetada
dentro del APK, no un paquete descargable independiente.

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
entrega en `dist/nexo-wear-1.1.0-debug.apk`.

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

1. En el reloj: **Ajustes › Sistema › Información › Números de compilación** (tocar 7 veces),
   luego **Ajustes › Desarrollo › Depuración ADB**.
2. Conectar por USB (si el reloj lo permite) o por Wi-Fi:

```bash
# Inalámbrico: el reloj y el PC deben estar en la misma red.
# En el reloj: Ajustes › Desarrollo › Depuración inalámbrica › Emparejar con código.
adb pair 192.168.1.50:37000     # IP:puerto y código que muestra el reloj
adb connect 192.168.1.50:5555   # IP:puerto de "Depuración inalámbrica"
adb devices                     # debe aparecer el reloj como "device"
```

3. Instalar y abrir:

```bash
adb install -r dist/nexo-wear-1.1.0-debug.apk
adb shell am start -n com.nexo.wear/.MainActivity
```

Para desinstalar: `adb uninstall com.nexo.wear`.

### Verificación del APK

```text
Archivo:  dist/nexo-wear-1.1.0-debug.apk
SHA-256:  BE2682DE5A70EFAE8AC857CBE97F8D865BEBD737B768195ADC92A922363B30A6
Tamaño:   36.544.043 bytes
```

El archivo `dist/SHA256SUMS.txt` contiene el hash en formato `sha256sum`. En Windows:

```powershell
Get-FileHash dist\nexo-wear-1.1.0-debug.apk -Algorithm SHA256
```

> **Validación en reloj (parcial):** una compilación previa de 1.1.0 se instaló y ejecutó en un
> Galaxy Watch 6 Classic SM-R960 (Wear OS 6, 480×480, 340 dpi): se revisaron el splash con el
> monograma «N», la portada con paleta morada, el título sin solapar la hora, el estado vacío
> completo, el pie «Más opciones» y el acceso a Opciones. Esa revisión permitió corregir el
> desplazamiento inicial de la lista de Opciones. El APK final de `dist/` incluye esa corrección y
> los márgenes circulares seguros, está verificado con compilación, pruebas unitarias, lint,
> `aapt2` y `apksigner`, y queda pendiente de reinstalar en el reloj para la revisión visual final
> del resto de pantallas. Ver [docs/TEST_REPORT.md](docs/TEST_REPORT.md) y
> [docs/LIMITATIONS.md](docs/LIMITATIONS.md).

## Pruebas

```bash
./gradlew test
```

Resultado verificado tras integrar Health: **90 pruebas unitarias (151 ejecuciones debug+release), 0 fallos**;
lint con **0 errores**. Ver [docs/TEST_REPORT.md](docs/TEST_REPORT.md)
para el detalle por módulo y las comprobaciones realizadas.

## Documentación

- [Arquitectura y decisiones](docs/ARCHITECTURE.md)
- [Contratos e interfaces](docs/INTERFACES.md)
- [Informe de pruebas](docs/TEST_REPORT.md)
- [Limitaciones conocidas](docs/LIMITATIONS.md)
- [Hoja de ruta](docs/ROADMAP.md)

## Alcance de esta entrega

Es una **base** con el módulo integrado Nexo Health; no incluye módulos funcionales externos, app de teléfono, app web, servidores,
catálogo remoto, sincronización ni agente de IA. El sistema de actualizaciones y la capa de
comunicación existen únicamente como **contratos** preparados para las siguientes fases. Ver
[docs/LIMITATIONS.md](docs/LIMITATIONS.md).
