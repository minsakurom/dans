package com.nexo.wear.feature.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nexo.core.contracts.diagnostics.DiagnosticsService
import com.nexo.core.contracts.diagnostics.DiagnosticsSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DiagnosticsUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val snapshot: DiagnosticsSnapshot? = null,
    val error: String? = null,
)

class DiagnosticsViewModel(
    private val diagnosticsService: DiagnosticsService,
) : ViewModel() {

    private val loading = MutableStateFlow(true)
    private val refreshing = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)

    val uiState: StateFlow<DiagnosticsUiState> = combine(
        diagnosticsService.snapshot,
        loading,
        refreshing,
        error,
    ) { snapshot, isLoading, isRefreshing, message ->
        DiagnosticsUiState(
            loading = isLoading,
            refreshing = isRefreshing,
            snapshot = snapshot,
            error = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = DiagnosticsUiState(
            loading = true,
            refreshing = false,
            snapshot = diagnosticsService.snapshot.value,
        ),
    )

    init {
        refresh()
    }

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            try {
                diagnosticsService.refresh()
                error.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error.value = "No se pudo actualizar el diagnóstico."
            } finally {
                refreshing.value = false
                loading.value = false
            }
        }
    }

    companion object {
        fun factory(diagnosticsService: DiagnosticsService): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { DiagnosticsViewModel(diagnosticsService) }
            }
    }
}
