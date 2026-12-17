package com.nexo.module.health.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.nexo.module.health.domain.HealthPermissionState
import com.nexo.module.health.domain.HealthPermissionStateProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Consulta los permisos mínimos necesarios para Nexo Health sin solicitar accesos no utilizados.
 */
class AndroidHealthPermissionProvider(
    private val context: Context,
) : HealthPermissionStateProvider {

    private val appContext = context.applicationContext
    private val _permissionState = MutableStateFlow(readCurrentState())
    override val permissionState: StateFlow<HealthPermissionState> = _permissionState.asStateFlow()

    override fun refresh() {
        _permissionState.value = readCurrentState()
    }

    private fun readCurrentState(): HealthPermissionState = HealthPermissionState(
        bodySensorsGranted = isGranted(Manifest.permission.BODY_SENSORS),
        activityRecognitionGranted = isGranted(Manifest.permission.ACTIVITY_RECOGNITION),
    )

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED
}
