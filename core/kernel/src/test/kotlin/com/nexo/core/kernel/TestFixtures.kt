package com.nexo.core.kernel

import com.nexo.core.contracts.module.ModuleContext
import com.nexo.core.contracts.module.ModuleDescriptor
import com.nexo.core.contracts.module.ModuleEnablement
import com.nexo.core.contracts.module.ModuleEnablementStore
import com.nexo.core.contracts.module.ModuleEntry
import com.nexo.core.contracts.module.ModuleFactory
import com.nexo.core.contracts.module.ModuleLogger
import com.nexo.core.contracts.module.ModuleScopedStorage
import com.nexo.core.contracts.module.ModuleScopedStorageFactory
import com.nexo.core.contracts.module.NexoModule
import com.nexo.core.contracts.version.ModuleApiVersion
import com.nexo.core.contracts.version.SemanticVersion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

internal fun descriptor(
    id: String = "nexo.test",
    name: String = "Módulo de prueba",
    enabledByDefault: Boolean = false,
    apiVersion: ModuleApiVersion = ModuleApiVersion.CURRENT,
) = ModuleDescriptor(
    id = id,
    name = name,
    version = SemanticVersion(1, 0, 0),
    description = "Descripción de prueba",
    author = "NEXO",
    apiVersion = apiVersion,
    enabledByDefault = enabledByDefault,
)

internal class FakeEnablementStore(
    initial: ModuleEnablement = ModuleEnablement(),
) : ModuleEnablementStore {
    private val _enablement = MutableStateFlow(initial)
    override val enablement: Flow<ModuleEnablement> = _enablement
    val decisions = mutableListOf<Pair<String, Boolean>>()
    var failure: Exception? = null

    override suspend fun setDecision(moduleId: String, enabled: Boolean) {
        failure?.let { throw it }
        decisions += moduleId to enabled
        val current = _enablement.value
        _enablement.value = if (enabled) {
            ModuleEnablement(current.explicitlyEnabledIds + moduleId, current.explicitlyDisabledIds - moduleId)
        } else {
            ModuleEnablement(current.explicitlyEnabledIds - moduleId, current.explicitlyDisabledIds + moduleId)
        }
    }

    fun current(): ModuleEnablement = _enablement.value
}

internal class InMemoryScopedStorage : ModuleScopedStorage {
    private val values = MutableStateFlow<Map<String, String>>(emptyMap())

    override suspend fun getString(key: String): String? = values.value[key]

    override suspend fun putString(key: String, value: String) {
        values.value = values.value + (key to value)
    }

    override suspend fun remove(key: String) {
        values.value = values.value - key
    }

    override fun observe(): Flow<Map<String, String>> = values.map { it.toMap() }
}

internal class FakeScopedStorageFactory : ModuleScopedStorageFactory {
    val requestedFor = mutableListOf<String>()
    val storages = mutableMapOf<String, InMemoryScopedStorage>()

    override fun forModule(moduleId: String): ModuleScopedStorage {
        requestedFor += moduleId
        return storages.getOrPut(moduleId) { InMemoryScopedStorage() }
    }
}

internal class TestModule(
    val tag: String,
    private val events: MutableList<String>,
) : NexoModule {
    var failOnCreate: Exception? = null
    var failOnEnable: Exception? = null
    var failOnDisable: Exception? = null
    var failOnDestroy: Exception? = null
    var context: ModuleContext? = null

    override suspend fun onCreate(context: ModuleContext) {
        events += "$tag:create"
        this.context = context
        failOnCreate?.let { throw it }
    }

    override suspend fun onEnable(context: ModuleContext) {
        events += "$tag:enable"
        failOnEnable?.let { throw it }
    }

    override suspend fun onDisable(context: ModuleContext) {
        events += "$tag:disable"
        failOnDisable?.let { throw it }
    }

    override suspend fun onDestroy() {
        events += "$tag:destroy"
        failOnDestroy?.let { throw it }
    }
}

internal class TestModuleFactory(
    private val tag: String,
    val events: MutableList<String>,
) : ModuleFactory {
    val created = mutableListOf<TestModule>()
    var failOnCreate: Exception? = null
    var failOnEnable: Exception? = null
    var failOnDisable: Exception? = null
    var failOnDestroy: Exception? = null

    override fun create(): NexoModule = TestModule(tag, events).also { module ->
        module.failOnCreate = failOnCreate
        module.failOnEnable = failOnEnable
        module.failOnDisable = failOnDisable
        module.failOnDestroy = failOnDestroy
        created += module
    }

    val latest: TestModule get() = created.last()
}

internal fun entry(
    descriptor: ModuleDescriptor,
    tag: String = descriptor.id,
    events: MutableList<String> = mutableListOf(),
): ModuleEntry = ModuleEntry(
    descriptor = descriptor,
    factory = TestModuleFactory(tag, events),
)

internal fun noOpLogger(): ModuleLogger = object : ModuleLogger {
    override fun info(message: String) = Unit
    override fun warn(message: String) = Unit
    override fun error(message: String) = Unit
}
