package com.nexo.phone

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch

@Composable
internal fun HealthScreen() {
    val context = LocalContext.current
    val repository = remember(context) { PhoneHealthRepository(context) }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var status by remember { mutableStateOf("Comprobando Health Connect…") }
    var data by remember { mutableStateOf("Aún no hay datos autorizados para mostrar.") }
    var available by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        scope.launch {
            if (granted.isEmpty()) {
                status = "No hay permisos autorizados"
                data = "No hay permisos de salud autorizados."
            } else {
                status = if (granted.containsAll(repository.permissions)) "Permisos concedidos" else "Permisos parciales"
                data = formatHealthResult(repository.readSummary())
            }
        }
    }

    DisposableEffect(lifecycleOwner, repository) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) scope.launch {
                when (repository.sdkStatus()) {
                    HealthConnectClient.SDK_AVAILABLE -> {
                        available = true
                        val result = repository.readSummary()
                        status = when (result) {
                            PhoneHealthReadResult.NoPermissions -> "Health Connect disponible; requiere autorización"
                            PhoneHealthReadResult.PermissionRevoked -> "Permisos revocados; autoriza de nuevo"
                            PhoneHealthReadResult.Failed -> "Health Connect disponible; no se pudo consultar"
                            is PhoneHealthReadResult.Available -> "Health Connect disponible; datos locales"
                        }
                        data = formatHealthResult(result)
                    }
                    HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {
                        available = false
                        status = "Instala o actualiza Health Connect para consultar datos locales"
                        data = "Health Connect no está listo en este dispositivo."
                    }
                    else -> {
                        available = false
                        status = "Health Connect no está disponible en este dispositivo"
                        data = "No hay una fuente de salud local disponible."
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HealthCard("Estado", status)
        HealthCard(
            "Permisos",
            "Al autorizar, NEXO solicita lectura de pasos, distancia y frecuencia cardíaca para este resumen. Puedes denegar o revocar cada permiso desde los ajustes de Health Connect.",
        )
        Button(onClick = { permissionLauncher.launch(repository.permissions) }, enabled = available) {
            Text("Autorizar lectura de salud")
        }
        Button(
            onClick = { scope.launch { data = formatHealthResult(repository.readSummary()) } },
            enabled = available,
        ) { Text("Actualizar resumen") }
        HealthCard("Resumen de salud local", data)
        HealthCard(
            "Origen y privacidad",
            "Health Connect es una fuente local. Los datos requieren autorización, conservan su origen y fecha cuando existe una medición. NEXO PHONE no los transmite al reloj.",
        )
    }
}

private fun formatHealthResult(result: PhoneHealthReadResult): String = when (result) {
    PhoneHealthReadResult.NoPermissions -> "Concede al menos un permiso de lectura para ver los datos disponibles."
    PhoneHealthReadResult.PermissionRevoked -> "Permiso revocado. Autoriza de nuevo Health Connect para consultar los datos."
    PhoneHealthReadResult.Failed -> "No se pudo consultar Health Connect. Inténtalo de nuevo más tarde."
    is PhoneHealthReadResult.Available -> with(result.summary) {
        buildString {
            append("Hoy: ")
            append(if (canReadSteps) stepsToday?.let { "$it pasos" } ?: "pasos no disponibles" else "pasos sin permiso")
            append(" · ")
            append(if (canReadDistance) distanceTodayMeters?.let { "%.0f m".format(it) } ?: "distancia no disponible" else "distancia sin permiso")
            appendLine(" (agregado local de Health Connect)")
            if (latestHeartRate != null) {
                append("Última frecuencia en 24 h: ${latestHeartRate.beatsPerMinute} lpm (${latestHeartRate.time}). ")
                append("Origen: ${latestHeartRate.sourcePackage}; dispositivo: ${PhoneHealthRepository.deviceLabel(latestHeartRate.deviceType)}.")
            } else if (canReadHeartRate) append("Sin registro de frecuencia cardíaca en las últimas 24 horas.")
            else append("Frecuencia cardíaca sin permiso.")
            appendLine()
            if (weeklySteps != null) {
                append("Actividad: últimos 7 días ${weeklySteps.latestSevenDaySteps} pasos en ${weeklySteps.latestDaysWithRecords} días con registro; ")
                append("7 anteriores ${weeklySteps.previousSevenDaySteps} pasos en ${weeklySteps.previousDaysWithRecords} días con registro.")
                appendLine()
                append("Historial diario de pasos: muestra solo días registrados; días sin datos no se representan como cero medido.")
            }
        }
    }
}

@Composable
private fun HealthCard(title: String, body: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body)
        }
    }
}
