# Hoja de ruta propuesta

La fase 1 deja una base estable. Las siguientes fases se proponen en orden de dependencia: primero
la distribución y la verificación, después los módulos reales y la comunicación, y al final los
servicios y el agente.

## Fase 1 - Base modular (completada)

- Arquitectura multi-módulo con contratos versionados.
- Registro y gestor de módulos con ciclo de vida y aislamiento de fallos.
- Persistencia DataStore, ajustes, conectividad y diagnóstico.
- Navegación y pantallas base de Wear OS.
- Contratos de actualizaciones y comunicación.
- APK debug instalable, pruebas unitarias y lint sin errores.
- Base 1.0.0 instalada y validada en Galaxy Watch 6 Classic SM-R960.

## Fase 1.1 - Rediseño de interfaz (implementado; falta completar la validación visual final en reloj)

- Splash de marca con monograma «N» y transición a la portada.
- Portada = lista de módulos con «Más opciones» discreto al fondo.
- Pantalla de opciones separada (Ajustes, Diagnóstico, Actualizaciones, Acerca de).
- Paleta morada oscura, insets de barra de estado y padding circular seguro.
- Pruebas de navegación, ViewModels y estado vacío; lint sin errores.
- Una build previa de 1.1.0 se instaló y revisó parcialmente en el SM-R960 (splash, portada, estado
  vacío, pie «Más opciones» y acceso a Opciones); esa revisión motivó la corrección del
  desplazamiento inicial de Opciones y del padding circular.
- Pendiente: reinstalar el APK final 1.1.0 en el reloj y revisar visualmente Opciones, Ajustes,
  Diagnóstico, Actualizaciones, Acerca de, gestos, persistencia de preferencias, batería y
  accesibilidad.

## Fase 2 - Instalación real y distribución privada

1. **Completar validación en hardware**: reinstalar la build final 1.1.0 en el Galaxy Watch 6
   Classic (Wear OS 6 / One UI 8 Watch) y revisar pantalla circular, insets, splash, gestos,
   batería y arranque en frío (la base 1.0.0 y la portada de una build previa de 1.1.0 ya se
   validaron en ese dispositivo).
2. **Firma de release**: keystore propio fuera del repositorio, variables de entorno y verificación
   de la firma del APK.
3. **CI**: compilar, ejecutar pruebas y lint en cada cambio; publicar artefactos en un repositorio
   privado de GitHub con control de versiones.
4. **Pruebas instrumentadas** mínimas: navegación entre las pantallas actuales y estados vacíos.
5. **Mejoras de base**: aplicar la preferencia de háptica, persistir el registro de diagnóstico
   (opcional y acotado), extraer cadenas a recursos, revisar accesibilidad.

Criterio de salida: APK de release firmado, instalado y validado en el reloj; CI en verde.

## Fase 3 — Sistema de actualizaciones

Implementar los contratos de `:core:update`:

1. `UpdateChecker` y una fuente de metadatos firmada (versión, notas, checksum, tamaño, firma).
2. `PackageVerifier` real: SHA-256, tamaño, certificado del firmante, `minSdk`, API de módulos y
   versión estrictamente mayor.
3. `UpdateInstaller` transaccional: descarga a área temporal, `stage`, `commit` y rollback; nunca
   dejar una instalación a medias.
4. Relevo por teléfono como fuente prioritaria y descarga directa desde el reloj como alternativa.
5. Flujo de UI: comprobar, mostrar notas, descargar, verificar, instalar y conservar la versión
   anterior si falla.
6. Modo desarrollo por ADB documentado y separado del canal estable.

Criterio de salida: actualización completa verificada de extremo a extremo, incluida una prueba de
fallo con rollback y versión anterior operativa.

## Fase 4 - Módulos reales y catálogo (inicio completado)

1. **Completado: Nexo Health 1.0.0** integrado dentro del APK y registrado como `NexoModule`, con
   Health Services, pantallas de salud, permisos bajo demanda y almacenamiento local aislado.
2. Empaquetar otros módulos internos (por ejemplo, temporizador o recordatorios) usando `NexoModule`.
3. Definir el formato de paquete de módulo y su verificación de firma.
4. Catálogo remoto firmado (`ModuleCatalog`) con versión, compatibilidad y dependencias.
5. Instalación/desinstalación de módulos integrada con el sistema de actualizaciones.
6. Aislamiento más fuerte si el modelo de amenaza lo exige (proceso separado o sandbox adicional).

Criterio de salida: catálogo y ciclo de paquetes firmados; el módulo interno de salud ya valida el contrato y ciclo de vida del núcleo.

## Fase 5 — Comunicación y app de teléfono

1. Implementar `WearDataLayerPort` con la Data Layer de Wear OS (mensajes y activos).
2. App Android de teléfono: emparejamiento, estado, relevo de actualizaciones y configuración.
3. Protocolo versionado (`MessageEnvelope`), reintentos, acuses y límites de tamaño.
4. Sincronización básica reloj ↔ teléfono (ajustes y estado, no datos sensibles).

Criterio de salida: el teléfono puede actuar como relevo de actualizaciones y sincronizar ajustes
con el reloj sin conexión directa a Internet.

## Fase 6 — Web de escritorio y nube

1. App web de escritorio para gestionar dispositivos, módulos y actualizaciones.
2. `CloudSyncPort` con autenticación, cifrado en tránsito y resolución de conflictos.
3. Panel de estado y diagnóstico remoto (solo datos saneados).
4. Distribución privada desde GitHub con artefactos firmados.

Criterio de salida: un usuario puede gestionar su reloj desde la web sin exponer datos sensibles.

## Fase 7 — Servicios externos y agente de IA

1. `ExternalServicePort` con allowlist de endpoints, timeouts y validación de respuestas.
2. Catálogo de servicios y permisos por módulo.
3. Agente de IA: interfaz de intenciones, confirmaciones explícitas y límites de acciones.
4. Registro de auditoría local de acciones sensibles.

Criterio de salida: integraciones externas opcionales, desactivables y sin acceso a datos fuera de
lo autorizado.

## Prioridades inmediatas (siguiente iteración)

| Prioridad | Tarea | Motivo |
| --- | --- | --- |
| Alta | Reinstalar y completar la validación visual en el Galaxy Watch 6 Classic del rediseño 1.1.0 final | La build previa se revisó parcialmente en reloj; la corrección de scroll y padding de la build final aún no se validó en dispositivo |
| Alta | Firma de release + CI | Permite distribuir y evita regresiones |
| Alta | Pruebas instrumentadas de navegación y estados vacíos | Cubre lo que las pruebas unitarias no alcanzan |
| Media | Aplicar la preferencia de háptica y extraer cadenas | Pule la experiencia y prepara localización |
| Media | Persistencia opcional del registro de diagnóstico | Facilita soporte en campo |
| Media | Diseño del formato de paquete de módulo y su firma | Desbloquea la fase 3/4 |
| Baja | Splits por ABI / minificación en release | Reduce el tamaño del APK |

## Riesgos y mitigaciones

| Riesgo | Mitigación |
| --- | --- |
| Versiones nuevas pueden requerir cambios coordinados de AGP, Kotlin o SDK | Validar compatibilidad y repetir la suite antes de actualizar el catálogo |
| Instalación dinámica de módulos introduce superficie de ataque | Solo paquetes firmados y verificados; sin ejecución arbitraria |
| Actualización fallida deja el reloj inservible | `stage/commit/rollback` y verificación previa obligatoria |
| Reloj sin conexión | La app base funciona offline; actualizaciones se difieren |
| Datos sensibles en el futuro | Cifrado de DataStore, minimización y auditoría antes de guardarlos |
| Fragmentación de Wear OS | `minSdk 33` y pruebas en el dispositivo objetivo; degradación elegante |
