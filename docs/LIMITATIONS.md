# Limitaciones conocidas

Estado de la entrega: **fase 1 (base modular)**. Las limitaciones siguientes son intencionadas o
dependen de recursos no disponibles en el entorno de validación.

## 1. Validación en hardware

- **No se ha instalado ni ejecutado en un reloj físico.** `adb devices` no mostró ningún
  dispositivo conectado y no se creó un emulador Wear OS.
- Por tanto, no están verificados en dispositivo: renderizado en pantalla circular, gesto de
  descarte, comportamiento del *time text*, consumo de batería, arranque en frío real, rotación de
  pantalla, accesibilidad ni respuesta táctil.
- La instalación por ADB está documentada, pero no se ejecutó en esta entrega. El APK sí se generó
  y se inspeccionó con `aapt2` (paquete, versión, SDK, permisos, manifiesto).
- No hay pruebas instrumentadas (`androidTest`) ni pruebas de UI Compose; la navegación y las
  pantallas se validaron por compilación y revisión de código.

## 2. Distribución y firma

- El APK de esta entrega es **debug**, firmado con la clave de depuración. No es apto para
  distribución pública.
- `assembleRelease` genera un APK **sin firmar** si no se definen las variables de entorno de firma.
- No hay firma por ABI ni *App Bundle*; el APK debug incluye las cuatro ABI (~31 MB).
- La minificación y el *shrink* de recursos están desactivados en release.

## 3. Módulos

- **No hay módulos funcionales instalados**: el gestor muestra el estado vacío previsto.
- Solo se admite un módulo si está compilado dentro del APK. No existe instalación dinámica de
  código, ni carga de DEX/APK externos.
- El catálogo de módulos disponibles está vacío (`EmptyModuleCatalog`).
- El aislamiento de fallos es **a nivel de excepción dentro del mismo proceso**, no de proceso
  separado. Un fallo nativo o un bloqueo del proceso completo no está contenido.
- Las capacidades declaradas por un módulo son informativas; no hay concesión de permisos ni
  negociación de capacidades en v1.

## 4. Funciones futuras (solo contratos)

No implementados en esta fase:

- Sistema de actualizaciones: consulta, descarga, verificación, instalación transaccional y
  rollback. Solo existen interfaces, tipos y la política de prioridad de fuentes.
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
  "Internet validada" depende de lo que informe el sistema.

## 6. UI y localización

- Los textos de UI están en **español dentro del código Kotlin** (excepto el nombre de la app en
  recursos). La localización a otros idiomas requerirá extraer cadenas a `strings.xml`.
- `supportsRtl="true"` está declarado, pero no se ha revisado el diseño en idiomas RTL.
- El tema es oscuro y fijo; no sigue el modo claro ni el color dinámico del sistema.
- No se han hecho pruebas de accesibilidad (TalkBack, tamaños de fuente grandes).

## 7. Compatibilidad de versiones

- `compileSdk`/`targetSdk` 36 y AGP 8.13.2. **Wear Compose 1.7.x no se puede usar** porque exige
  `compileSdk 37` y AGP 9.1; por eso se fijó Wear Compose 1.6.1.
- `minSdk` 33: no se instala en relojes con Wear OS anterior a Android 13.
- La compilación y las pruebas se ejecutaron solo en Windows. No se verificó en Linux/macOS,
  aunque el proyecto no contiene rutas absolutas ni pasos específicos de Windows.
- Android Lint muestra 19 avisos de versiones más recientes disponibles; son intencionados.

## 8. Proceso

- No hay CI/CD, pruebas automáticas en *pull requests* ni publicación automatizada.
- No hay migraciones de esquema probadas más allá de la versión 1; el esquema inicial es la
  primera versión.
- El repositorio no tiene commits: los archivos están en el árbol de trabajo sin confirmar.
