package com.castrolabs.kbsupernova.ui.settings

import androidx.compose.foundation.layout.FlowRow
import com.castrolabs.kbsupernova.ui.theme.LocalKbLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.castrolabs.kbsupernova.BuildConfig
import com.castrolabs.kbsupernova.KbApplication
import com.castrolabs.kbsupernova.core.data.DataGraph
import com.castrolabs.kbsupernova.core.data.repo.AppSettings
import com.castrolabs.kbsupernova.core.data.repo.NavigationMode
import com.castrolabs.kbsupernova.core.iptv.PlaylistSource
import com.castrolabs.kbsupernova.core.model.ChannelStatus
import com.castrolabs.kbsupernova.core.model.SyncResult
import com.castrolabs.kbsupernova.ui.components.BrandWordmark
import com.castrolabs.kbsupernova.ui.components.KbButton
import com.castrolabs.kbsupernova.ui.components.statusColor
import com.castrolabs.kbsupernova.ui.theme.KbColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

class SettingsViewModel(private val graph: DataGraph) : ViewModel() {
    val settings = graph.settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    val latest = graph.catalog.observeLatestSync().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val syncing = graph.scheduler.observeSyncRunning().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val diagnostics = graph.scheduler.observeDiagnostics().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val statusCounts = graph.catalog.observeStatusCounts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    val total = graph.catalog.observeActiveCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun setMode(mode: NavigationMode) = viewModelScope.launch { graph.settings.setNavigationMode(mode) }
    fun setEpg(enabled: Boolean) = viewModelScope.launch { graph.settings.setEpgEnabled(enabled) }
    fun syncNow() = graph.scheduler.syncNow("manual")
    fun diagnose() = graph.scheduler.runDiagnostics(120)
    suspend fun history(): List<SyncResult> = graph.catalog.recentSyncs(5)

    companion object {
        val Factory = viewModelFactory {
            initializer { SettingsViewModel((this[APPLICATION_KEY] as KbApplication).dataGraph) }
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenLists: () -> Unit = {}, vm: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory)) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val latest by vm.latest.collectAsStateWithLifecycle()
    val syncing by vm.syncing.collectAsStateWithLifecycle()
    val diag by vm.diagnostics.collectAsStateWithLifecycle()
    val counts by vm.statusCounts.collectAsStateWithLifecycle()
    val total by vm.total.collectAsStateWithLifecycle()
    val history by produceState(emptyList<SyncResult>(), latest) { value = vm.history() }
    val first = remember { FocusRequester() }
    val layout = LocalKbLayout.current
    LaunchedEffect(Unit) { if (!layout.touch) runCatching { first.requestFocus() } }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    LazyColumn(
        Modifier.fillMaxSize().background(KbColors.BackdropGradient).testTag("settings"),
        contentPadding = if (layout.compact) PaddingValues(horizontal = 12.dp, vertical = 14.dp) else PaddingValues(horizontal = 72.dp, vertical = 36.dp),
        verticalArrangement = Arrangement.spacedBy(if (layout.compact) 12.dp else 22.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (layout.compact) KbButton("Volver", onBack, icon = "←", iconOnly = true, modifier = Modifier.padding(end = 12.dp))
                Text("Configuración", style = if (layout.compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
                    color = KbColors.TextPrimary, modifier = Modifier.weight(1f))
                if (!layout.compact) KbButton("Volver", onBack, icon = "←")
            }
        }
        item {
            Card("Modo de navegación durante la reproducción") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NavigationMode.entries.forEachIndexed { i, mode ->
                        KbButton(
                            mode.label, { vm.setMode(mode) }, selected = settings.navigationMode == mode,
                            modifier = (if (i == 0) Modifier.focusRequester(first) else Modifier).testTag("mode:${mode.name}"),
                        )
                    }
                }
                Text(settings.navigationMode.description, color = KbColors.TextSecondary)
            }
        }
        item {
            Card("Mis listas IPTV") {
                Text("Importá tus propias listas M3U por URL o desde un archivo.", color = KbColors.TextSecondary)
                KbButton("Administrar mis listas", onOpenLists, vector = com.castrolabs.kbsupernova.ui.components.KbIcons.PlaylistAdd,
                    modifier = Modifier.testTag("open-lists"))
            }
        }
        item {
            Card("Catálogo") {
                Text("$total canales activos · actualización automática una vez al mes", color = KbColors.TextPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    KbButton(if (syncing) "Actualizando…" else "Actualizar ahora", { if (!syncing) vm.syncNow() }, icon = "↻",
                        modifier = Modifier.testTag("sync-now"))
                    KbButton(
                        diag?.let { "Diagnosticando ${it.done}/${it.total}" } ?: "Diagnosticar canales",
                        { if (diag == null) vm.diagnose() }, icon = "✓",
                    )
                }
                latest?.let { r ->
                    Text(
                        "Última sincronización: ${fmt.format(Date(r.finishedAt))} · ${if (r.success) "correcta" else "con error"} · ${r.trigger}",
                        color = if (r.success) KbColors.Success else KbColors.Error,
                    )
                    Text(r.message, color = KbColors.TextSecondary)
                } ?: Text("Todavía no se sincronizó el catálogo.", color = KbColors.TextSecondary)
                if (history.size > 1) {
                    Text("Historial", style = MaterialTheme.typography.titleMedium, color = KbColors.TextPrimary)
                    history.drop(1).forEach { r ->
                        Text("• ${fmt.format(Date(r.finishedAt))} — ${if (r.success) "OK" else "Error"} (${r.trigger}): ${r.message}",
                            color = KbColors.TextMuted, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    }
                }
                Text(
                    "El diagnóstico prueba como máximo 120 canales por vez (3 en paralelo, con pausas por servidor), " +
                        "priorizando favoritos y Argentina. Sólo descarga listas y unos pocos KB de un segmento.",
                    color = KbColors.TextMuted, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        item {
            Card("Estado de los canales") {
                ChannelStatus.entries.forEach { s ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("●", color = statusColor(s) ?: KbColors.TextSecondary)
                        Text(s.label, color = KbColors.TextPrimary, modifier = Modifier.weight(1f))
                        Text("${counts[s] ?: 0}", color = KbColors.TextSecondary)
                    }
                }
                Text(
                    "\"Disponible y reproducible\" sólo se asigna si un segmento de video respondió o si el reproductor mostró imagen; " +
                        "una respuesta HTTP exitosa no alcanza.",
                    color = KbColors.TextMuted, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        item {
            Card("Guía de programación (EPG)") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    KbButton("Activada", { vm.setEpg(true) }, selected = settings.epgEnabled)
                    KbButton("Desactivada", { vm.setEpg(false) }, selected = !settings.epgEnabled)
                }
                val src = settings.epgUrls.joinToString().ifEmpty { "ninguna declarada todavía" }
                Text("Fuentes XMLTV declaradas por las listas: $src", color = KbColors.TextSecondary)
                Text("Si un canal no tiene datos de guía se muestra \"Sin información de programación\"; nunca se inventa.",
                    color = KbColors.TextMuted, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Card("Acerca de") {
                BrandWordmark(markSize = 36.dp, titleSize = 22.sp)
                Text("Versión ${BuildConfig.VERSION_NAME} · Desarrollado por Castro Labs", color = KbColors.TextSecondary)
                Text("Fuentes: " + PlaylistSource.entries.joinToString { it.displayName }, color = KbColors.TextSecondary)
                Text(
                    "KB SUPERNOVA TV no aloja contenido. Reproduce enlaces públicos indexados por el proyecto comunitario iptv-org. " +
                        "No incluye enlaces piratas, credenciales compartidas ni mecanismos para eludir DRM. " +
                        "Las señales comerciales se muestran sólo con fines informativos.",
                    color = KbColors.TextMuted, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}


@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    val compact = LocalKbLayout.current.compact
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(KbColors.Surface.copy(alpha = 0.7f)).padding(if (compact) 16.dp else 26.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall, color = KbColors.TextPrimary)
        content()
    }
}
