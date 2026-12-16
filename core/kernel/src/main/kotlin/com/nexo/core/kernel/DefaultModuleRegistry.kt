package com.nexo.core.kernel

import com.nexo.core.contracts.diagnostics.ErrorReporter
import com.nexo.core.contracts.module.ModuleDescriptorValidator
import com.nexo.core.contracts.module.ModuleEntry
import com.nexo.core.contracts.module.ModuleRegistrationResult
import com.nexo.core.contracts.module.ModuleRegistry
import com.nexo.core.contracts.module.ModuleRegistrySnapshot
import com.nexo.core.contracts.module.ModuleValidationResult
import com.nexo.core.contracts.module.RegisteredModule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Registro de módulos en memoria, seguro para acceso concurrente y sin dependencias de Android.
 *
 * El registro no ejecuta código de módulos: solo valida descriptores y mantiene la lista de
 * módulos registrados. Un identificador duplicado nunca reemplaza al módulo existente.
 */
class DefaultModuleRegistry(
    private val errorReporter: ErrorReporter = ErrorReporter { _, _, _ -> },
) : ModuleRegistry {

    private val lock = Any()
    private val entries = LinkedHashMap<String, ModuleEntry>()
    private val _snapshot = MutableStateFlow(ModuleRegistrySnapshot())

    override val snapshot: StateFlow<ModuleRegistrySnapshot> = _snapshot.asStateFlow()

    override fun register(entry: ModuleEntry): ModuleRegistrationResult = synchronized(lock) {
        val validation = ModuleDescriptorValidator.validate(entry.descriptor)
        if (validation is ModuleValidationResult.Invalid) {
            errorReporter.report(
                source = SOURCE,
                code = "MODULE_REJECTED",
                message = "Módulo '${entry.descriptor.id.take(ModuleDescriptorValidator.MAX_ID_LENGTH)}' rechazado: " +
                    validation.errors.joinToString(separator = ",") { it.name },
            )
            return ModuleRegistrationResult.Rejected(validation.errors)
        }

        if (entries.containsKey(entry.descriptor.id)) {
            return ModuleRegistrationResult.DuplicateId
        }

        entries[entry.descriptor.id] = entry
        publishLocked()
        ModuleRegistrationResult.Registered
    }

    override fun unregister(moduleId: String): Boolean = synchronized(lock) {
        val removed = entries.remove(moduleId) != null
        if (removed) publishLocked()
        removed
    }

    override fun entry(moduleId: String): ModuleEntry? = synchronized(lock) { entries[moduleId] }

    private fun publishLocked() {
        _snapshot.value = ModuleRegistrySnapshot(
            modules = entries.values.map { RegisteredModule(descriptor = it.descriptor, origin = it.origin) },
        )
    }

    private companion object {
        const val SOURCE = "ModuleRegistry"
    }
}
