package com.nexo.core.kernel

import com.nexo.core.contracts.module.AvailableModule
import com.nexo.core.contracts.module.ModuleCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Catálogo vacío para la aplicación base. El catálogo remoto (firmado y verificado) se añadirá
 * en una fase posterior; hasta entonces NEXO muestra un estado vacío honesto.
 */
class EmptyModuleCatalog : ModuleCatalog {
    private val _modules = MutableStateFlow<List<AvailableModule>>(emptyList())
    override val modules: StateFlow<List<AvailableModule>> = _modules.asStateFlow()
}
