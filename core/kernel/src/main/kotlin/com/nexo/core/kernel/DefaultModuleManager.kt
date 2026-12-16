package com.nexo.core.kernel

import com.nexo.core.contracts.core.NexoCore
import com.nexo.core.contracts.diagnostics.ErrorReporter
import com.nexo.core.contracts.module.ModuleContext
import com.nexo.core.contracts.module.ModuleDescriptorValidator
import com.nexo.core.contracts.module.ModuleEnablement
import com.nexo.core.contracts.module.ModuleEnablementStore
import com.nexo.core.contracts.module.ModuleInfo
import com.nexo.core.contracts.module.ModuleLogger
import com.nexo.core.contracts.module.ModuleManager
import com.nexo.core.contracts.module.ModuleManagerState
import com.nexo.core.contracts.module.ModuleOperationResult
import com.nexo.core.contracts.module.ModuleRegistry
import com.nexo.core.contracts.module.ModuleRuntimeState
import com.nexo.core.contracts.module.ModuleScopedStorage
import com.nexo.core.contracts.module.ModuleScopedStorageFactory
import com.nexo.core.contracts.module.ModuleValidationResult
import com.nexo.core.contracts.module.NexoModule
import com.nexo.core.contracts.version.ModuleApiVersion
import com.nexo.core.contracts.version.SemanticVersion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Implementación del gestor de módulos.
 *
 * Invariantes:
 * 1. Todas las operaciones que modifican estado se serializan con un [Mutex].
 * 2. Las excepciones de un módulo nunca escapan al núcleo ni a la interfaz: se registran en el
 *    [ErrorReporter], el módulo pasa a `FAILED` y los demás módulos continúan funcionando.
 * 3. Las decisiones del usuario (activar/desactivar) se persisten en [ModuleEnablementStore] y
 *    prevalecen sobre `enabledByDefault`.
 * 4. Un módulo deshabilitado o fallido nunca conserva una instancia viva: se destruye antes de
 *    liberar la referencia.
 */
class DefaultModuleManager(
    private val registry: ModuleRegistry,
    private val enablementStore: ModuleEnablementStore,
    private val errorReporter: ErrorReporter,
    private val storageFactory: ModuleScopedStorageFactory,
    private val hostVersion: SemanticVersion = NexoCore.VERSION,
    private val hostApiVersion: ModuleApiVersion = NexoCore.MODULE_API_VERSION,
) : ModuleManager {

    private class RuntimeRecord(
        var state: ModuleRuntimeState = ModuleRuntimeState.DISABLED,
        var instance: NexoModule? = null,
        var context: ModuleContext? = null,
        var lastError: String? = null,
    )

    private val mutex = Mutex()
    private val records = LinkedHashMap<String, RuntimeRecord>()
    private val busyIds = mutableSetOf<String>()
    private var enablement = ModuleEnablement()
    private var initialized = false

    private val _state = MutableStateFlow(ModuleManagerState())
    override val state: StateFlow<ModuleManagerState> = _state.asStateFlow()

    override suspend fun initialize() {
        mutex.withLock {
            if (initialized) return
            val loaded = try {
                enablementStore.enablement.first()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportFailure(
                    code = "ENABLEMENT_LOAD_FAILED",
                    message = "No se pudieron cargar las preferencias de módulos: ${InMemoryErrorLog.describe(e)}",
                )
                ModuleEnablement()
            }
            enablement = loaded
            reconcileLocked()
            initialized = true
            publishLocked()
        }
    }

    override suspend fun refresh() {
        mutex.withLock {
            reconcileLocked()
            publishLocked()
        }
    }

    override suspend fun setEnabled(moduleId: String, enabled: Boolean): ModuleOperationResult {
        return mutex.withLock {
            val record = records[moduleId] ?: return@withLock ModuleOperationResult.ModuleNotFound
            val registered = registry.snapshot.value.modules.firstOrNull { it.descriptor.id == moduleId }
                ?: return@withLock ModuleOperationResult.ModuleNotFound

            if (enabled) {
                if (record.state == ModuleRuntimeState.ENABLED) return@withLock ModuleOperationResult.NoChange
            } else {
                if (record.state == ModuleRuntimeState.DISABLED) {
                    // Guardar la decisión explícita evita que un módulo con enabledByDefault vuelva
                    // a activarse en el siguiente arranque.
                    persistDecision(moduleId, enabled = false)?.let { return@withLock it }
                    return@withLock ModuleOperationResult.NoChange
                }
            }

            busyIds += moduleId
            publishLocked()
            try {
                if (enabled) {
                    persistDecision(moduleId, enabled = true)?.let { return@withLock it }
                    activateLocked(moduleId, record)
                    if (record.state == ModuleRuntimeState.ENABLED) {
                        ModuleOperationResult.Success
                    } else {
                        ModuleOperationResult.Failure(record.lastError ?: "No se pudo activar el módulo")
                    }
                } else {
                    persistDecision(moduleId, enabled = false)?.let { return@withLock it }
                    deactivateLocked(moduleId, record)
                }
            } finally {
                busyIds -= moduleId
                publishLocked()
            }
        }
    }

    /** Reconcilia los módulos registrados con las instancias en memoria. Requiere el mutex tomado. */
    private suspend fun reconcileLocked() {
        val registeredById = registry.snapshot.value.modules.associateBy { it.descriptor.id }

        // 1. Bajas: módulos que ya no están en el registro.
        val removedIds = records.keys.filter { it !in registeredById }
        for (moduleId in removedIds) {
            val record = records[moduleId] ?: continue
            val instance = record.instance
            val context = record.context
            if (instance != null) {
                if (record.state == ModuleRuntimeState.ENABLED) {
                    try {
                        instance.onDisable(context ?: emptyContext(moduleId))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        reportFailure(
                            code = "MODULE_DISABLE_FAILED",
                            message = "Fallo al desactivar '$moduleId' durante la baja: ${InMemoryErrorLog.describe(e)}",
                        )
                    }
                }
                destroyQuietly(moduleId, instance)
            }
            records.remove(moduleId)
        }

        // 2. Altas: módulos registrados que aún no estaban reconciliados.
        for ((moduleId, registered) in registeredById) {
            if (records.containsKey(moduleId)) continue
            val record = RuntimeRecord()
            records[moduleId] = record
            if (enablement.effectiveEnabled(registered.descriptor)) {
                activateLocked(moduleId, record)
            }
        }
    }

    private suspend fun activateLocked(
        moduleId: String,
        record: RuntimeRecord,
    ) {
        val entry = registry.entry(moduleId)
        if (entry == null) {
            record.state = ModuleRuntimeState.FAILED
            record.lastError = "El módulo ya no está disponible en el registro"
            return
        }

        val validation = ModuleDescriptorValidator.validate(entry.descriptor, hostApiVersion, hostVersion)
        if (validation is ModuleValidationResult.Invalid) {
            record.state = ModuleRuntimeState.FAILED
            record.lastError = "Módulo incompatible con esta versión del núcleo"
            reportFailure(
                code = "MODULE_INCOMPATIBLE",
                message = "No se activó '$moduleId': ${validation.errors.joinToString(separator = ",") { it.name }}",
            )
            return
        }

        // Si venía de un intento fallido, descartar la instancia anterior antes de crear otra.
        record.instance?.let { destroyQuietly(moduleId, it) }
        record.instance = null
        record.context = null

        var instance: NexoModule? = null
        try {
            instance = entry.factory.create()
            val context = DefaultModuleContext(
                moduleId = moduleId,
                hostVersion = hostVersion,
                moduleApiVersion = hostApiVersion,
                storage = storageFactory.forModule(moduleId),
                logger = ScopedModuleLogger(moduleId, errorReporter),
            )
            instance.onCreate(context)
            instance.onEnable(context)
            record.instance = instance
            record.context = context
            record.state = ModuleRuntimeState.ENABLED
            record.lastError = null
        } catch (e: CancellationException) {
            withContextNonCancellableDestroy(moduleId, instance)
            record.instance = null
            record.context = null
            record.state = ModuleRuntimeState.DISABLED
            throw e
        } catch (e: Exception) {
            val description = InMemoryErrorLog.describe(e)
            withContextNonCancellableDestroy(moduleId, instance)
            record.instance = null
            record.context = null
            record.state = ModuleRuntimeState.FAILED
            record.lastError = description
            reportFailure(
                code = "MODULE_ENABLE_FAILED",
                message = "No se pudo activar el módulo '$moduleId': $description",
            )
        }
    }

    private suspend fun deactivateLocked(moduleId: String, record: RuntimeRecord): ModuleOperationResult {
        val instance = record.instance
        val context = record.context
        if (instance == null) {
            record.state = ModuleRuntimeState.DISABLED
            record.lastError = null
            return ModuleOperationResult.Success
        }

        return try {
            instance.onDisable(context ?: emptyContext(moduleId))
            destroyQuietly(moduleId, instance)
            record.instance = null
            record.context = null
            record.state = ModuleRuntimeState.DISABLED
            record.lastError = null
            ModuleOperationResult.Success
        } catch (e: CancellationException) {
            withContextNonCancellableDestroy(moduleId, instance)
            record.instance = null
            record.context = null
            record.state = ModuleRuntimeState.DISABLED
            throw e
        } catch (e: Exception) {
            val description = InMemoryErrorLog.describe(e)
            withContextNonCancellableDestroy(moduleId, instance)
            record.instance = null
            record.context = null
            record.state = ModuleRuntimeState.FAILED
            record.lastError = description
            reportFailure(
                code = "MODULE_DISABLE_FAILED",
                message = "No se pudo desactivar el módulo '$moduleId': $description",
            )
            ModuleOperationResult.Failure(description)
        }
    }

    /** Persiste la decisión. Devuelve un fallo si el almacenamiento no pudo guardarla. */
    private suspend fun persistDecision(moduleId: String, enabled: Boolean): ModuleOperationResult.Failure? {
        return try {
            enablementStore.setDecision(moduleId, enabled)
            enablement = enablement.withDecision(moduleId, enabled)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val description = InMemoryErrorLog.describe(e)
            val message = "No se pudo guardar la preferencia del módulo '$moduleId': $description"
            reportFailure(code = "MODULE_PERSIST_FAILED", message = message)
            ModuleOperationResult.Failure(message)
        }
    }

    private suspend fun destroyQuietly(moduleId: String, instance: NexoModule) {
        try {
            instance.onDestroy()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            reportFailure(
                code = "MODULE_DESTROY_FAILED",
                message = "Fallo al liberar el módulo '$moduleId': ${InMemoryErrorLog.describe(e)}",
            )
        }
    }

    /** Limpieza best-effort que se ejecuta aunque el job esté cancelado. Nunca relanza excepciones. */
    private suspend fun withContextNonCancellableDestroy(moduleId: String, instance: NexoModule?) {
        if (instance == null) return
        withContext(NonCancellable) {
            try {
                instance.onDestroy()
            } catch (e: CancellationException) {
                reportFailure(
                    code = "MODULE_DESTROY_FAILED",
                    message = "Fallo al liberar el módulo '$moduleId' durante cancelación",
                )
            } catch (e: Exception) {
                reportFailure(
                    code = "MODULE_DESTROY_FAILED",
                    message = "Fallo al liberar el módulo '$moduleId': ${InMemoryErrorLog.describe(e)}",
                )
            }
        }
    }

    private fun emptyContext(moduleId: String): ModuleContext = DefaultModuleContext(
        moduleId = moduleId,
        hostVersion = hostVersion,
        moduleApiVersion = hostApiVersion,
        storage = storageFactory.forModule(moduleId),
        logger = ScopedModuleLogger(moduleId, errorReporter),
    )

    private fun reportFailure(code: String, message: String) {
        errorReporter.report(source = SOURCE, code = code, message = message)
    }

    private fun publishLocked() {
        val registeredById = registry.snapshot.value.modules.associateBy { it.descriptor.id }
        _state.value = ModuleManagerState(
            initialized = initialized,
            modules = records.mapNotNull { (moduleId, record) ->
                val registered = registeredById[moduleId] ?: return@mapNotNull null
                ModuleInfo(
                    descriptor = registered.descriptor,
                    origin = registered.origin,
                    state = record.state,
                    lastError = record.lastError,
                )
            }.sortedWith(compareBy({ it.descriptor.name.lowercase() }, { it.id })),
            busyModuleIds = busyIds.toSet(),
        )
    }

    private fun ModuleEnablement.withDecision(moduleId: String, enabled: Boolean): ModuleEnablement =
        if (enabled) {
            ModuleEnablement(
                explicitlyEnabledIds = explicitlyEnabledIds + moduleId,
                explicitlyDisabledIds = explicitlyDisabledIds - moduleId,
            )
        } else {
            ModuleEnablement(
                explicitlyEnabledIds = explicitlyEnabledIds - moduleId,
                explicitlyDisabledIds = explicitlyDisabledIds + moduleId,
            )
        }

    private companion object {
        const val SOURCE = "ModuleManager"
    }
}

/** Implementación del contexto acotado entregado a los módulos. */
internal class DefaultModuleContext(
    override val moduleId: String,
    override val hostVersion: SemanticVersion,
    override val moduleApiVersion: ModuleApiVersion,
    override val storage: ModuleScopedStorage,
    override val logger: ModuleLogger,
) : ModuleContext

/** Logger de módulo que canaliza avisos y errores al registro de diagnóstico del núcleo. */
internal class ScopedModuleLogger(
    private val moduleId: String,
    private val errorReporter: ErrorReporter,
) : ModuleLogger {
    override fun info(message: String) = Unit

    override fun warn(message: String) {
        errorReporter.report("module:$moduleId", "MODULE_WARNING", message)
    }

    override fun error(message: String) {
        errorReporter.report("module:$moduleId", "MODULE_ERROR", message)
    }
}
