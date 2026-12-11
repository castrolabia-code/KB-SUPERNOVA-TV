package com.castrolabs.kbsupernova.ui.lists

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.castrolabs.kbsupernova.KbApplication
import com.castrolabs.kbsupernova.core.data.DataGraph
import com.castrolabs.kbsupernova.core.data.repo.ImportOutcome
import com.castrolabs.kbsupernova.core.data.repo.UserPlaylist
import com.castrolabs.kbsupernova.core.iptv.SafeHttp
import com.castrolabs.kbsupernova.ui.components.KbButton
import com.castrolabs.kbsupernova.ui.components.KbIcon
import com.castrolabs.kbsupernova.ui.components.KbIcons
import com.castrolabs.kbsupernova.ui.components.KbTextField
import com.castrolabs.kbsupernova.ui.theme.KbColors
import com.castrolabs.kbsupernova.ui.theme.LocalKbLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

data class ListsMessage(val text: String, val error: Boolean)

class ListsViewModel(private val graph: DataGraph) : ViewModel() {
    val lists: StateFlow<List<UserPlaylist>> =
        graph.userLists.observeLists().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<ListsMessage?>(null)
    val message: StateFlow<ListsMessage?> = _message.asStateFlow()

    fun importUrl(name: String, url: String) = run { graph.userLists.importFromUrl(name, url) }

    fun importFile(context: Context, uri: Uri, name: String) = run {
        val text = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { SafeHttp.readLimited(it, MAX_FILE_BYTES) }
                ?.toString(Charsets.UTF_8)
        } ?: return@run ImportOutcome.Failure("No se pudo leer el archivo")
        graph.userLists.importText(name.ifBlank { displayName(context, uri) ?: "Mi lista" }, text)
    }

    fun refresh(id: Long) = run { graph.userLists.refresh(id) }

    fun delete(list: UserPlaylist) {
        viewModelScope.launch {
            graph.userLists.delete(list.id)
            _message.value = ListsMessage("Se eliminó \"${list.name}\" y sus canales", error = false)
        }
    }

    fun showError(text: String) {
        _message.value = ListsMessage(text, error = true)
    }

    private fun run(block: suspend () -> ImportOutcome) {
        if (_busy.value) return
        _busy.value = true
        _message.value = null
        viewModelScope.launch {
            val outcome = try {
                block()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                ImportOutcome.Failure(e.message ?: e.javaClass.simpleName)
            }
            _message.value = when (outcome) {
                is ImportOutcome.Success -> ListsMessage(
                    buildString {
                        append("\"${outcome.list.name}\": ${outcome.channels} canales importados")
                        if (outcome.skippedDuplicates > 0) append(" · ${outcome.skippedDuplicates} repetidos omitidos")
                        if (outcome.skippedAdult > 0) append(" · ${outcome.skippedAdult} para adultos excluidos")
                    },
                    error = false,
                )
                is ImportOutcome.Failure -> ListsMessage(outcome.message, error = true)
            }
            _busy.value = false
        }
    }

    private fun displayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.substringBeforeLast('.') else null
        }
    }.getOrNull()

    companion object {
        private const val MAX_FILE_BYTES = 20L * 1024 * 1024

        val Factory = viewModelFactory {
            initializer { ListsViewModel((this[APPLICATION_KEY] as KbApplication).dataGraph) }
        }
    }
}

/** "Mis listas IPTV": importar listas M3U propias por URL o desde un archivo. */
@Composable
fun ListsScreen(
    onBack: () -> Unit,
    onOpenList: (Long) -> Unit,
    vm: ListsViewModel = viewModel(factory = ListsViewModel.Factory),
) {
    val lists by vm.lists.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val layout = LocalKbLayout.current
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<Long?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFile(context, uri, name)
    }

    LazyColumn(
        Modifier.fillMaxSize().background(KbColors.BackdropGradient).testTag("lists"),
        contentPadding = if (layout.compact) PaddingValues(horizontal = 14.dp, vertical = 14.dp) else PaddingValues(horizontal = 72.dp, vertical = 36.dp),
        verticalArrangement = Arrangement.spacedBy(if (layout.compact) 14.dp else 22.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (layout.compact) KbButton("Volver", onBack, vector = KbIcons.Back, iconOnly = true, modifier = Modifier.padding(end = 12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Mis listas IPTV", style = if (layout.compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
                        color = KbColors.TextPrimary)
                    Text("Agregá tus propias listas M3U / M3U8 y miralas junto al resto de los canales",
                        style = MaterialTheme.typography.bodyMedium, color = KbColors.TextSecondary)
                }
                if (!layout.compact) KbButton("Volver", onBack, vector = KbIcons.Back)
            }
        }
        item {
            Panel("Agregar una lista") {
                KbTextField(name, { name = it }, "Nombre (opcional), p. ej. \"Mi proveedor\"", Modifier.fillMaxWidth().testTag("list-name"),
                    icon = KbIcons.ListIcon, maxLength = 60)
                KbTextField(url, { url = it.trim() }, "Dirección de la lista: https://…/lista.m3u", Modifier.fillMaxWidth().testTag("list-url"),
                    icon = KbIcons.Link, keyboardType = KeyboardType.Uri)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    KbButton(
                        if (busy) "Importando…" else "Importar desde URL",
                        { if (!busy) vm.importUrl(name, url) },
                        vector = KbIcons.Add,
                        modifier = Modifier.testTag("import-url"),
                    )
                    KbButton(
                        "Elegir archivo .m3u",
                        {
                            if (!busy) {
                                try {
                                    picker.launch(arrayOf("*/*"))
                                } catch (_: ActivityNotFoundException) {
                                    vm.showError("Este dispositivo no tiene un selector de archivos. Usá la importación por URL.")
                                }
                            }
                        },
                        vector = KbIcons.Folder,
                    )
                }
                message?.let {
                    Row(
                        Modifier.clip(RoundedCornerShape(10.dp))
                            .background((if (it.error) KbColors.Error else KbColors.Success).copy(alpha = 0.12f))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("lists-message"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        KbIcon(if (it.error) KbIcons.Info else KbIcons.Verified, if (it.error) KbColors.Error else KbColors.Success, size = 18.dp)
                        Text(it.text, color = if (it.error) KbColors.Error else KbColors.Success, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(
                    "Importá sólo listas que tengas derecho a usar (por ejemplo, las de tu proveedor o listas públicas). " +
                        "KB SUPERNOVA TV no provee ni verifica la legalidad del contenido de listas de terceros. " +
                        "El contenido para adultos se excluye automáticamente.",
                    color = KbColors.TextMuted, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (lists.isEmpty()) {
            item {
                Panel("Tus listas") {
                    Text("Todavía no importaste ninguna lista.", color = KbColors.TextSecondary)
                }
            }
        } else {
            item {
                Text("Tus listas", style = MaterialTheme.typography.headlineSmall, color = KbColors.TextPrimary)
            }
            items(lists, key = { it.id }) { list ->
                ListRow(
                    list = list,
                    busy = busy,
                    confirming = confirmDelete == list.id,
                    onOpen = { onOpenList(list.id) },
                    onRefresh = { vm.refresh(list.id) },
                    onDelete = {
                        if (confirmDelete == list.id) {
                            confirmDelete = null
                            vm.delete(list)
                        } else {
                            confirmDelete = list.id
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ListRow(
    list: UserPlaylist,
    busy: Boolean,
    confirming: Boolean,
    onOpen: () -> Unit,
    onRefresh: () -> Unit,
    onDelete: () -> Unit,
) {
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    Panel(null, Modifier.testTag("list:${list.id}")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KbIcon(KbIcons.PlaylistAdd, KbColors.Accent, size = 26.dp)
            Column(Modifier.weight(1f)) {
                Text(list.name, style = MaterialTheme.typography.titleLarge, color = KbColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${list.channelCount} canales · ${list.sourceUrl?.let { "desde URL" } ?: "desde archivo"} · actualizada ${fmt.format(Date(list.updatedAt))}",
                    style = MaterialTheme.typography.bodySmall, color = KbColors.TextSecondary,
                )
                list.lastError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = KbColors.Error) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            KbButton("Ver canales", onOpen, vector = KbIcons.Play)
            if (list.sourceUrl != null) KbButton("Actualizar", { if (!busy) onRefresh() }, vector = KbIcons.Refresh)
            KbButton(if (confirming) "Confirmar: eliminar" else "Eliminar", onDelete, vector = KbIcons.Delete, selected = confirming)
        }
    }
}

@Composable
private fun Panel(title: String?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val compact = LocalKbLayout.current.compact
    Column(
        modifier.widthIn(max = 980.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(KbColors.Surface.copy(alpha = 0.8f))
            .padding(if (compact) 16.dp else 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (title != null) Text(title, style = MaterialTheme.typography.titleLarge, color = KbColors.TextPrimary)
        content()
    }
}
