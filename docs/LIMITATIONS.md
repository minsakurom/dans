# Limitaciones conocidas

Estado de la entrega: **fase 1 (base modular) + rediseño de interfaz 1.1.0**. Las limitaciones
siguientes son intencionadas o dependen de recursos no disponibles en el entorno de validación.

## 1. Validación en hardware

- La **base 1.0.0** se instaló y ejecutó anteriormente en un Galaxy Watch 6 Classic **SM-R960**
  (Wear OS 6 / API 36, 480×480, 340 dpi) mediante ADB inalámbrico: arranque sin bloqueos y capturas
  de portada, módulos, ajustes y diagnóstico.
- Una **compilación previa del rediseño 1.1.0** se instaló y ejecutó en el mismo SM-R960 con
  autorización del usuario. Se revisaron el splash con el monograma «N», la paleta morada, el
  título «Módulos» sin solaparse con la hora, el estado vacío completo, el pie «Más opciones» y el
  acceso a Opciones.
- Esa revisión detectó que la lista de Opciones se posicionaba inicialmente en el segundo elemento y
  recortaba la primera tarjeta bajo el título. Se corrigió en la build final del APK
  (`initialCenterItemIndex = 0`, padding lateral de 16 dp, margen inferior seguro de 48 dp sin pie
  y altura táctil de 48 dp), pero el APK final de `dist/` **no se reinstaló** en el reloj porque la
  sesión de revisión se cerró a petición del usuario.
- Por tanto, con la build final quedan pendientes de validar en dispositivo: las pantallas
  Opciones, Ajustes, Diagnóstico, Actualizaciones y Acerca de, la persistencia de preferencias, el
  gesto de descarte, el arranque en frío, el consumo de batería, la accesibilidad y TalkBack.
- El APK final sí se generó y se inspeccionó con `aapt2` y `apksigner` (paquete, versión, SDK,
  permisos, manifiesto y firma v2), y se verificó con `test`, `lint`, `assembleDebug` y
  `assembleRelease`.
- No hay pruebas instrumentadas (`androidTest`) ni pruebas de UI Compose; la navegación y las
  pantallas se validaron por compilación, pruebas unitarias de ViewModels/navegación, revisión de
  código y la revisión visual parcial en reloj descrita arriba.

## 2. Distribución y firma

- El APK de esta entrega es **debug**, firmado con la clave de depuración. No es apto para
  distribución pública.
- `assembleRelease` genera un APK **sin firmar** si no se definen las variables de entorno de firma.
- No hay firma por ABI ni *App Bundle*; el APK debug incluye las cuatro ABI (~31,7 MB).
- La minificación y el *shrink* de recursos están desactivados en release.

## 3. Módulos

- **Nexo Health 1.0.0 está integrado** como módulo compilado (`nexo.health`), activable y desactivable desde el administrador. El catálogo externo sigue vacío y no hay instalación dinámica.
- Solo se admite un módulo si está compilado dentro del APK. No existe instalación dinámica de
  código, ni carga de DEX/APK externos.
- El catálogo de módulos disponibles está vacío (`EmptyModuleCatalog`).
- El aislamiento de fallos es **a nivel de excepción dentro del mismo proceso**, no de proceso
  separado. Un fallo nativo o un bloqueo del proceso completo no está contenido.
- Las capacidades declaradas por un módulo son informativas; no existe una concesión genérica de
  permisos por el núcleo. Nexo Health gestiona sus dos permisos específicos dentro de la app.

### Nexo Health

- Utiliza Health Services local de Wear OS. Health Connect y sincronización con el teléfono no están
  implementados; no se transmiten datos de salud fuera del reloj.
- Pasos, distancia y frecuencia cardíaca dependen de capacidades, permisos y mediciones que el
  dispositivo/sistema exponga. Si faltan, la UI muestra que no hay datos; no se generan valores de
  demostración.
- El tiempo activo se estima a partir de pasos y queda marcado como estimado. La comparación
  semanal e insights son descriptivos, no médicos.
- El ajuste de recordatorios solo afecta los insights locales generados al abrir la pantalla;
  todavía no programa notificaciones ni alarmas del sistema.
- Las mediciones puntuales de frecuencia cardíaca solo duran mientras se solicita esa acción; el
  seguimiento pasivo depende de la preferencia del módulo y puede no entregar datos continuamente.
- La pantalla y el flujo de permisos aún no se han validado visualmente en hardware real. No hay
  pruebas instrumentadas de sensores ni permisos del sistema.

## 4. Funciones futuras (solo contratos)

No implementados en esta fase:

- Sistema de actualizaciones: consulta, descarga, verificación, instalación transaccional y
  rollback. Solo existen interfaces, tipos y la política de prioridad de fuentes. La pantalla
  **Actualizaciones** es informativa y muestra «No disponible».
- App de teléfono Android y relevo por Wear OS Data Layer.
- App web de escritorio.
- Servicios externos, sincronización en la nube y repositorio privado de distribución.
- Catálogo remoto/firmado de módulos.
- Agente de IA.
- Comprobación automática de actualizaciones: la preferencia existe y se persiste, pero no dispara
  nada.

## 5. Comportamiento y datos

- La preferencia de **vibración háptica** se guarda, pero todavía no se aplica a interacciones de
  la UI (no hay llamadas de háptica).
- El registro de diagnóstico es **en memoria**: se pierde al reiniciar, guarda como máximo 50
  entradas y no se puede exportar.
- `ModuleLogger.info` no se almacena; solo `warn`/`error` llegan al registro.
- El diagnóstico se actualiza al cambiar las fuentes y con el botón de refresco; no hay monitor en
  segundo plano ni histórico.
- DataStore no está cifrado. Solo contiene preferencias y datos de módulos no sensibles; el archivo
  vive en el almacenamiento privado de la app. Si en el futuro se guardan secretos, habrá que
  añadir cifrado.
- La conectividad se consulta con `ACCESS_NETWORK_STATE`; no se abre ninguna conexión. El estado
  «Internet validada» depende de lo que informe el sistema.
- El splash tiene una duración fija de ~900 ms; no se adapta al tiempo de arranque real ni es
  configurable. Se muestra de nuevo solo si la actividad se recrea desde cero.

## 6. UI y localización

- Los textos de UI están en **español dentro del código Kotlin** (excepto el nombre de la app en
  recursos). La localización a otros idiomas requerirá extraer cadenas a `strings.xml`.
- `supportsRtl="true"` está declarado, pero no se ha revisado el diseño en idiomas RTL.
- El tema es oscuro fijo (paleta morada); no sigue el modo claro ni el color dinámico del sistema.
- No se han hecho pruebas de accesibilidad (TalkBack, tamaños de fuente grandes). El pie «Más
  opciones» tiene 48 dp de altura táctil, pero el resto de la interfaz no se ha auditado con
  TalkBack.
- El rediseño asume pantallas circulares de Wear OS; no se probó en pantallas cuadradas ni en
  otros tamaños.

## 7. Compatibilidad de versiones

- `compileSdk`/`targetSdk` 36 y AGP 8.13.2; el proyecto usa Wear Compose 1.6.1.
- `minSdk` 33: no se instala en relojes con Wear OS anterior a Android 13.
- La compilación y las pruebas se ejecutaron solo en Windows. No se verificó en Linux/macOS,
  aunque el proyecto no contiene rutas absolutas ni pasos específicos de Windows.
- Android Lint muestra 21 avisos de versiones más recientes disponibles; no son errores de lint.

## 8. Proceso

- No hay CI/CD, pruebas automáticas en *pull requests* ni publicación automatizada.
- No hay migraciones de esquema probadas más allá de la versión 1; el esquema inicial es la
  primera versión y 1.1.0 no lo modifica.
- El repositorio no tiene commits: los archivos están en el árbol de trabajo sin confirmar.
