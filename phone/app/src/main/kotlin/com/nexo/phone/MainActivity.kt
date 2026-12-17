package com.nexo.phone

import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.IOException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NexoPhoneApp() }
    }
}

private enum class Screen(val label: String) {
    HOME("Inicio"), DEVICES("Dispositivos"), MODULES("Módulos"), HEALTH("Salud"),
    UPDATES("Actualizaciones"), DIAGNOSTICS("Diagnóstico"), SETTINGS("Ajustes"),
}

@Composable
private fun NexoPhoneApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val darkKey = remember { booleanPreferencesKey("dark_theme") }
    val darkFlow = remember {
        context.phonePreferences.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { it[darkKey] ?: true }
    }
    val dark by darkFlow.collectAsState(initial = true)
    var screen by rememberSaveable { mutableStateOf(Screen.HOME.name) }
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        Scaffold(bottomBar = {
            NavigationBar {
                listOf(Screen.HOME, Screen.DEVICES, Screen.MODULES, Screen.HEALTH).forEach { item ->
                    NavigationBarItem(
                        selected = screen == item.name,
                        onClick = { screen = item.name },
                        icon = { Text(item.label.take(1)) },
                        label = { Text(item.label) },
                    )
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("NEXO PHONE", style = MaterialTheme.typography.headlineMedium)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Screen.UPDATES, Screen.DIAGNOSTICS, Screen.SETTINGS).forEach { item ->
                        Button(onClick = { screen = item.name }) { Text(item.label) }
                    }
                }
                when (Screen.valueOf(screen)) {
                    Screen.HOME -> HomeScreen()
                    Screen.DEVICES -> DevicesScreen()
                    Screen.MODULES -> ModulesScreen()
                    Screen.HEALTH -> HealthScreen()
                    Screen.UPDATES -> UpdatesScreen()
                    Screen.DIAGNOSTICS -> DiagnosticsScreen()
                    Screen.SETTINGS -> SettingsScreen(dark = dark, onDarkChange = { value -> scope.launch { context.phonePreferences.edit { it[darkKey] = value } } })
                }
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun HomeScreen() {
    InfoCard("Estado de NEXO", "Aplicación del teléfono lista. El reloj aún no tiene una sincronización confirmada en esta sesión.")
    InfoCard("Dispositivos", "El estado remoto aparecerá cuando el reloj NEXO responda por Wear OS Data Layer.")
    InfoCard("Módulos", "Los módulos del reloj se muestran desde el último estado recibido; no se inventan valores locales.")
}

@Composable
private fun DevicesScreen() {
    InfoCard("Reloj NEXO", "Sin sincronización reciente. Comprueba que NEXO esté instalado en el reloj, que ambos APK usen el mismo certificado y que Google Play services esté disponible.")
    InfoCard("Privacidad", "Wear OS Data Layer puede enrutar datos mediante servicios de Google. Esta versión no transmite datos de salud.")
}

@Composable
private fun ModulesScreen() {
    InfoCard("Administrador de módulos", "El catálogo remoto estará disponible al completar el enlace con el reloj.")
    InfoCard("Estado", "No se muestra una lista vacía como si el reloj no tuviera módulos. La conexión todavía no ha entregado un estado verificable.")
}

@Composable
private fun UpdatesScreen() {
    InfoCard("Centro de actualizaciones", "No hay un origen de actualizaciones configurado. La instalación y transferencia de paquetes al reloj no están disponibles todavía.")
}

@Composable
private fun DiagnosticsScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    @Suppress("DEPRECATION")
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "desconocida" }
    InfoCard("Diagnóstico del teléfono", "NEXO PHONE $version · Android API ${Build.VERSION.SDK_INT} · datos y preferencias locales disponibles.")
    InfoCard("Diagnóstico del reloj", "Sin datos remotos recibidos. No se presenta el estado del teléfono como diagnóstico del reloj.")
}

@Composable
private fun SettingsScreen(dark: Boolean, onDarkChange: (Boolean) -> Unit) {
    InfoCard("Apariencia", "Preferencia guardada localmente en este teléfono.")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Tema oscuro")
        Switch(checked = dark, onCheckedChange = onDarkChange)
    }
    InfoCard("Privacidad", "Los datos de Health Connect se consultan solo con permiso. Esta versión no sincroniza ni envía datos de salud.")
}
