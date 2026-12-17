# Arquitectura de NEXO

## 1. Principios

1. **Núcleo pequeño y estable.** Todo lo que un módulo necesita está detrás de un contrato en
   `:core:contracts`. El núcleo no conoce módulos concretos.
2. **Dependencias en una sola dirección.** `app → feature → core`; nunca al revés. Los módulos
   `core/*` no dependen de `feature/*` ni de `app`.
3. **Contratos versionados.** La API de módulos (`major.minor`) y la versión del núcleo son
   independientes de la versión de la app Android.
4. **Sin código dinámico.** En esta fase los módulos se compilan e integran en el APK. No se
   descarga ni ejecuta código arbitrario. El catálogo y las actualizaciones futuras siempre
   verificarán integridad y firma antes de instalar.
5. **Fallo aislado.** Una excepción de un módulo se registra, deja el módulo en `FAILED` y no
   tumba el resto de la aplicación.
6. **Sin trabajo en segundo plano innecesario.** La UI solo observa `StateFlow`; las operaciones
   de disco son suspendidas y no bloquean el hilo principal.

## 2. Mapa de módulos

```text
app
 ├─ feature:modules        ┐
 ├─ feature:options        │
 ├─ feature:settings       ├─> core:designsystem
 ├─ feature:diagnostics    ┘        core:contracts
 │
 ├─ core:kernel        (registro + gestor de módulos + registro de errores)
 ├─ core:storage       (DataStore)
 ├─ core:diagnostics   (proveedores Android + servicio de diagnóstico)
 ├─ core:navigation    (destinos + abstracción de navegación)
 ├─ core:update        (solo contratos, JVM)
 └─ core:communication (solo contratos, JVM)
```

| Módulo | Tipo | Responsabilidad |
| --- | --- | --- |
| `:app` | APK Wear | Contenedor manual de dependencias, splash de marca, tema, `NavHost`, arranque del núcleo. |
| `:core:contracts` | JVM | Contratos y tipos puros: versiones, módulos, ajustes, conectividad, diagnóstico. Sin Android. |
| `:core:update` | JVM | Contratos del sistema de actualizaciones (consulta, fuentes, verificación, instalación transaccional). |
| `:core:communication` | JVM | Contratos de comunicación (Data Layer, nube, servicios externos, mensajes versionados). |
| `:core:kernel` | AAR | `DefaultModuleRegistry`, `DefaultModuleManager`, `InMemoryErrorLog`, `EmptyModuleCatalog`. |
| `:core:storage` | AAR | Fachada `NexoLocalStorage` + implementaciones DataStore. |
| `:core:diagnostics` | AAR | `AndroidConnectivityMonitor`, `AndroidAppInfoProvider`, `DefaultDiagnosticsService`. |
| `:core:designsystem` | AAR Compose | Tema morado oscuro de NEXO y componentes reutilizables (pantalla con insets, filas, tarjetas, pie, vacío, monograma). |
| `:core:navigation` | JVM | `NexoDestination` y `NexoNavigator` (sin dependencia de Navigation Compose). |
| `:feature:modules` | AAR Compose | Portada: lista de módulos instalados/disponibles y activación persistida. |
| `:feature:options` | AAR Compose | Hub de opciones, pantalla de Actualizaciones y Acerca de (con `AppInfoViewModel`). |
| `:feature:settings` | AAR Compose | Información de app, conectividad y preferencias. |
| `:feature:diagnostics` | AAR Compose | Fotografía de diagnóstico y refresco manual. |
| `:modules:health` | AAR Compose | Módulo integrado `nexo.health` 1.0.0: Health Services, permisos, historial local, cálculo de actividad e insights descriptivos. Depende de contratos, diseño y navegación; el núcleo no depende del módulo. |
| `:core:sync` | JVM | DTO y codec versionado para resúmenes remotos del reloj. Excluye salud, almacenamiento de módulos, credenciales y errores internos. |
| `:core:communication-wear` | AAR Android | Adaptador Wear OS Data Layer compartido entre reloj y teléfono para descubrimiento y RPC breves. |
| `:phone:app` | APK Android | Aplicación complementaria con Material 3, caché local, conexión remota y lectura autorizada local de Health Connect. No instancia el gestor de módulos del reloj. |

### Grafo de dependencias (detalle)

- `feature:*` → `core:contracts`, `core:designsystem`, lifecycle/ViewModel.
- `core:kernel` → `core:contracts`.
- `core:storage` → `core:contracts`, DataStore, okio.
- `core:diagnostics` → `core:contracts`.
- `core:designsystem` → Wear Compose Material 3.
- `app` → todos los anteriores + features.
- `modules:health` → `core:contracts`, `core:designsystem`, `core:navigation` y Health Services; se conecta desde `app` mediante el registro público y rutas de UI.
- `core:sync` → `core:communication` + serialización Kotlin; el reloj y el teléfono comparten sus DTO.
- `core:communication-wear` → `core:communication` + Google Play services Wearable; lo usan `:app` y `:phone:app`.
- `phone:app` → contratos compartidos, sync, comunicación Wearable y Health Connect; mantiene su propia UI Android.

No hay dependencias circulares ni dependencias de `core` hacia features.

El APK del teléfono usa namespace `com.nexo.phone`, pero debe conservar `applicationId = com.nexo.wear` para satisfacer la identidad de Wear OS Data Layer. Ambos APK deben llevar el mismo certificado: debug keystore común en la máquina de desarrollo y keystore compartido de release fuera del repositorio.

## 3. Arranque

`NexoApplication.onCreate()` crea `NexoContainer` y llama a `start()`. El contenedor construye el
grafo y arranca tres trabajos en un `CoroutineScope` de aplicación (`SupervisorJob` +
`Dispatchers.Default`):

1. Observa `SettingsRepository.settings` para habilitar/deshabilitar el registro de errores.
2. Ejecuta `ModuleManager.initialize()` (carga decisiones persistidas y reconcilia el registro).
3. Refresca `StorageStatusProvider` para que el diagnóstico tenga datos reales desde el inicio.

`MainActivity` solo compone `NexoApp(container)`. Ninguna inicialización bloquea el hilo principal.

## 4. Inyección de dependencias

Se usa **inyección manual** en `:app` (`NexoContainer`). No hay Hilt/Koin:

- Grafo explícito y legible en un único archivo.
- Sin generación de código ni coste de arranque.
- Las features reciben sus dependencias por fábricas de `ViewModel` (`viewModelFactory`), solo con
  los contratos que usan.

## 5. Gestión de módulos

```text
ModuleEntry(descriptor, factory, origin)
        │
        ▼
ModuleRegistry.register()  → valida descriptor + compatibilidad, rechaza duplicados
        │
        ▼
ModuleManager.initialize()/refresh()  → reconcilia registro ↔ instancias
        │
        ├─ ModuleEnablementStore (decisión del usuario)
        ├─ ModuleScopedStorageFactory (datos aislados)
        └─ ErrorReporter (fallos saneados)
```

- El registro es la **única puerta de alta** de módulos. Un `id` duplicado nunca sobrescribe.
- El gestor serializa las operaciones con un `Mutex` y publica `ModuleManagerState` (instalados,
  activos, fallidos, operaciones en curso).
- Al activar: `factory.create()` → `onCreate(context)` → `onEnable(context)`. Al desactivar:
  `onDisable(context)` → `onDestroy()`. La instancia se descarta.
- Las decisiones explícitas del usuario (`setEnabled`) se persisten y tienen prioridad sobre
  `enabledByDefault`.
- Si falla la creación o el ciclo de vida, el módulo pasa a `FAILED`, se guarda un mensaje saneado
  (`lastError`) y se destruye la instancia de forma best-effort incluso con el job cancelado
  (`NonCancellable`).
- El contexto del módulo nunca entrega el `Context` de Android ni el contenedor: solo versión del
  host, API, almacenamiento aislado y logger.

### Añadir un módulo en esta fase

1. Implementar `NexoModule` + `ModuleFactory` en el módulo Gradle del módulo funcional.
2. Declarar su `ModuleDescriptor` (id, versión, API, capacidades, `enabledByDefault`).
3. Registrarlo en `NexoContainer.start()` antes de `initialize()`:

```kotlin
moduleRegistry.register(
    ModuleEntry(
        descriptor = descriptor,
        factory = ModuleFactory { MyModule() },
        origin = ModuleOrigin.BUILT_IN,
    ),
)
```

El gestor lo reconciliará en el siguiente `refresh()`/`initialize()` y aparecerá en la pantalla de
módulos. No hay que tocar la UI ni el núcleo.

## 6. Persistencia

Un único archivo DataStore de Preferences:
`files/datastore/nexo.preferences_pb` (almacenamiento privado de la app).

| Vista | Claves |
| --- | --- |
| `DataStoreSettingsRepository` | `settings_haptics_enabled`, `settings_auto_update_check_enabled`, `settings_diagnostics_logging_enabled` |
| `DataStoreModuleStateStore` | `module_state_<moduleId>` = `enabled` / `disabled` |
| `DataStoreModuleScopedStorageFactory` | `module_data_<moduleId>.<clave>` |
| `DataStoreStorageStatusProvider` | Metadatos de solo lectura: presencia, tamaño, decisiones, esquema |

Decisiones:

- **Room no es necesario**: no hay consultas relacionales ni grandes volúmenes; Preferences cubre
  claves simples y aisladas por módulo.
- Se usa `OkioStorage` sobre `FileSystem.SYSTEM` para que la escritura atómica funcione igual en
  Android y en la JVM de escritorio (Windows), lo que permite probar la persistencia real con
  pruebas unitarias.
- Las claves de módulo se validan (identificador y longitud); los valores se limitan a 8 KiB y las
  claves a 64 caracteres.
- `android:allowBackup="false"` y reglas de extracción vacías: los datos no salen del reloj.
- La versión 1.1.0 no modifica claves, esquema ni contratos de almacenamiento.

## 7. Diagnóstico

`DefaultDiagnosticsService` combina en un `StateFlow<DiagnosticsSnapshot>`:

- `AppInfoProvider` (PackageManager),
- `StorageStatusProvider` (DataStore),
- `ModuleManager` y `ModuleRegistry`,
- `ModuleCatalog`,
- `ErrorLogReader`,
- `ConnectivityMonitor`.

El estado se recalcula al cambiar cualquiera de esas fuentes. `refresh()` relee almacenamiento y
conectividad bajo demanda. Los servicios futuros aparecen como `PLANNED`, no simulados.

El registro de errores (`InMemoryErrorLog`) es acotado (últimos 50), sanea mensajes (sin saltos de
línea, longitud máxima 240) y puede desactivarse desde Ajustes. No persiste entre reinicios.

## 8. Navegación y UI

- **Splash de marca** gestionado en `:app` (`NexoApp`) antes del `NavHost`: monograma «N» y nombre
  «NEXO» sobre fondo oscuro durante ~900 ms, con transición `Crossfade` a la portada. Sin textos de
  verificación.
- `NexoDestination` define rutas estables: `modules` (inicio), `options`, `settings`, `diagnostics`,
  `updates` y `about`. La versión 1.0.0 usaba `home`, `modules`, `settings` y `diagnostics`; el
  rediseño 1.1.0 traslada el inicio a `modules` y añade las pantallas del hub de opciones.
- `:app` implementa `NexoNavigator` sobre `NavHostController`; las features reciben callbacks, no el
  `NavController`.
- `SwipeDismissableNavHost` de Wear Compose aporta el gesto de descarte y la navegación circular.
- `NexoScreen` (en `:core:designsystem`) es el contenedor común:
  - aplica `WindowInsets.statusBars.union(WindowInsets(top = 22.dp))` para que el título nunca quede
    bajo el reloj del sistema ni en el borde de la pantalla circular;
  - mantiene el título fijo, fuera del área de desplazamiento;
  - usa `ScalingLazyColumn` sin auto-centrado, con `initialCenterItemIndex = 0` para que el primer
    elemento empiece arriba (no centrado en el segundo), padding lateral seguro de 16 dp y margen
    inferior de 48 dp cuando no hay pie fijo, para que el último elemento quede dentro del círculo;
  - admite un `footer` fijo al fondo (en la portada, el texto discreto «Más opciones») con margen
    inferior seguro y altura táctil mínima de 48 dp.
- **Portada = Módulos:** sin tarjetas de diagnóstico; solo título, lista de módulos y el acceso a
  opciones. El estado vacío muestra el mensaje literal de producto.
- **Opciones:** hub con Ajustes, Diagnóstico, Actualizaciones y Acerca de. Ninguna de esas pantallas
  aparece en la portada.
- **Tema:** `NexoTheme` / `NexoPalette` viven en `:core:designsystem`. Paleta morada/malva/violeta
  sobre negros con matiz violeta (`#0B0712`), sin blanco puro ni fondos claros; acento lavanda
  (`#CBA6FF`). El tema es oscuro fijo y se aplica a toda la app.
- **Componentes reutilizables:** `NexoScreen`, `NexoSectionLabel`, `NexoStatusBadge`,
  `NexoStatusTone`, `NexoCard`, `NexoDetailRow`, `NexoSwitchRow`, `NexoNavRow`, `NexoFooterLink`,
  `NexoEmptyState` y `NexoMonogram`.
- Las pantallas usan `collectAsStateWithLifecycle()` y estados inmutables.

## 9. Contratos futuros

### Actualizaciones (`:core:update`)

Flujo previsto: `UpdateChecker` → `UpdateSourcePolicy` (teléfono > descarga directa > ADB) →
`UpdateSource.download` → `PackageVerifier` (checksum, tamaño, firma, SDK, API de módulos,
versión) → `UpdateInstaller.stage/commit/rollback`. `InstallCommitResult.Failed` exige
`activeVersionPreserved = true` cuando se conserva la versión funcional.

También fija `PrivateDistributionRepository` para un repositorio privado (por ejemplo, GitHub
Releases privado): artefactos versionados con checksum y tamaño, sin credenciales en el contrato.

La pantalla **Actualizaciones** de `:feature:options` solo muestra la versión instalada, el canal y
que la comprobación no está disponible; no simula búsquedas ni descargas.

### Comunicación (`:core:communication`)

`Transport` (Data Layer, red directa, nube), `WearDataLayerPort`, `CloudSyncPort`,
`ExternalServicePort`, `CommunicationHub` y un puerto explícito `AiAgentPort`. `PeerKind` identifica
reloj, teléfono, app web de escritorio, servicio externo y nube. Los mensajes usan `MessageEnvelope`
con versión de protocolo, ruta validada y carga útil máxima de 256 KiB.

## 10. Decisiones de arquitectura (ADR resumidas)

| # | Decisión | Motivo | Consecuencia |
| --- | --- | --- | --- |
| 1 | Kotlin + Compose for Wear OS Material 3, actividad única | UI declarativa, componentes circulares y gestos de Wear | Requiere versiones alineadas de Compose/Wear |
| 2 | Multi-módulo Gradle con `core`/`feature` | Límites de dependencia verificables por el compilador | Más módulos y configuración inicial |
| 3 | Contratos en JVM puro, sin Android | Reutilizables y testeables rápido; futuros clientes no dependen de Android | Los proveedores Android viven en módulos aparte |
| 4 | Inyección manual en `:app` | Grafo pequeño, sin generación de código ni coste de arranque | El contenedor crece con la app; revisar si supera ~10 servicios |
| 5 | Un solo DataStore Preferences, sin Room | Datos clave-valor, sin relaciones ni consultas complejas | Migraciones manuales si el esquema crece |
| 6 | `OkioStorage` para DataStore | Escritura atómica consistente en Android y JVM (pruebas en Windows) | Dependencia explícita de okio |
| 7 | Sin carga de código dinámico | Seguridad: nada de DEX descargado sin verificación | Los módulos se integran en el APK en esta fase |
| 8 | Aislamiento de fallos en el gestor | Un módulo defectuoso no puede tumbar NEXO | Estados `FAILED` visibles y registro acotado |
| 9 | Contratos de update/communication separados | Evitar que el núcleo dependa de implementaciones futuras | Dos módulos JVM solo con interfaces y tipos |
| 10 | Versiones fijadas: AGP 8.13.2, Kotlin 2.2.21, compileSdk 36, Wear Compose 1.6.1 | Conjunto estable verificado para la base actual | Evaluar compatibilidad completa antes de actualizar versiones |
| 11 | `NexoNavigator` como abstracción | Las features no dependen de Navigation Compose | Una capa mínima de adaptación en `:app` |
| 12 | Textos de UI en español dentro de Kotlin; nombre de app en recursos | Entrega en español, sin infraestructura de traducción todavía | Localización futura requiere extraer cadenas |
| 13 | Rediseño 1.1.0: portada de módulos, opciones aparte, splash y paleta morada | Prioridad a una portada limpia y a que el resto de la app quede a un toque discreto; identidad morada sobre AMOLED | `feature:home` se sustituye por `feature:options`; solo cambia presentación, no contratos |
| 14 | Insets de barra de estado + margen seguro circular en `NexoScreen` | En 1.0.0 la cabecera quedaba bajo el reloj del sistema y se cortaban valores | Todas las pantallas pasan por el mismo contenedor con título fijo y pie opcional |
| 15 | Pantalla de Actualizaciones informativa | El sistema de actualizaciones solo existe como contrato | Se comunica «No disponible» sin simular comprobaciones |

## 11. Seguridad y robustez

- Permisos: `ACCESS_NETWORK_STATE` para estado de red, más `BODY_SENSORS` y `ACTIVITY_RECOGNITION`
  solicitados por Nexo Health bajo demanda. No se declara `INTERNET`.
- Sin credenciales, tokens ni claves en el código ni en el APK.
- `usesCleartextTraffic="false"`, backup y transferencia de datos deshabilitados.
- Entradas validadas: IDs, versiones, checksums, rutas y cargas de mensajes; límites de tamaño.
- Todas las llamadas a APIs del sistema en diagnóstico están protegidas con `try/catch`.
- Errores saneados: sin trazas completas ni datos sensibles; el registro puede desactivarse.
- Operaciones de disco en corrutinas; la UI nunca bloquea.

## 12. Rendimiento

- Sin sondeo ni temporizadores: solo `StateFlow` y refrescos explícitos (el único retardo es el
  splash de ~900 ms antes de mostrar la portada).
- Listas de Wear con `ScalingLazyColumn` y claves estables.
- Un único DataStore y escrituras puntuales; el diagnóstico no hace E/S en el constructor.
- Registro de errores en memoria y acotado (50 entradas).
- APK de depuración ~31,7 MB por incluir las cuatro ABI y la librería nativa de DataStore; un APK
  release por ABI o con splits reduciría el tamaño.
