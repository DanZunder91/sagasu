package app.sagasu.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sagasu.SagasuApp
import app.sagasu.ScreenSignals
import app.sagasu.data.AppIndex
import app.sagasu.data.IconCache
import app.sagasu.data.IndexedApp
import app.sagasu.namepack.NamePackStatus
import app.sagasu.search.Hit
import app.sagasu.search.TermKind

private val Dim = Color.White.copy(alpha = 0.7f)

@Composable
fun SearchScreen(app: SagasuApp, signals: ScreenSignals) {
    val index by app.index.collectAsState()
    val settings by app.userStore.data.collectAsState()
    val phoneSearch by app.namePack.status.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var editingKey by rememberSaveable { mutableStateOf<String?>(null) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val icons = app.repository.icons

    val hits = remember(query, index) { index.search(app.engine, query) }

    fun edit(item: IndexedApp) {
        editingKey = item.entry.key
    }

    LaunchedEffect(signals.resets) {
        if (signals.resets > 0) {
            query = ""
            editingKey = null
            showHelp = false
        }
    }
    LaunchedEffect(signals.resumes, settings.autoKeyboard) {
        if (signals.resumes > 0 && settings.autoKeyboard && editingKey == null) {
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }
    LaunchedEffect(query) { listState.scrollToItem(0) }

    BackHandler(enabled = query.isNotEmpty()) { query = "" }

    Box(
        Modifier
            .fillMaxSize()
            .background(Scrim),
    ) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            SearchBar(
                query = query,
                onQueryChange = { query = it },
                onGo = { hits.firstOrNull()?.let { edit(it.item) } },
                focusRequester = focusRequester,
            ) {
                MainMenu(
                    autoKeyboard = settings.autoKeyboard,
                    onAutoKeyboard = app.userStore::setAutoKeyboard,
                    phoneSearch = phoneSearch,
                    onAddToPhoneSearch = { app.namePack.add(context) },
                    onRemoveFromPhoneSearch = { app.namePack.remove(context) },
                    onHelp = { showHelp = true },
                )
            }
            if (query.isBlank()) {
                BrowseList(index, icons, listState, onEdit = ::edit) {
                    if (phoneSearch.needsCard()) {
                        PhoneSearchCard(phoneSearch, onAdd = { app.namePack.add(context) }, onDismiss = app.namePack::dismiss)
                    }
                }
            } else {
                ResultList(query, hits, icons, listState, onEdit = ::edit)
            }
        }
    }

    val editing = editingKey?.let { key -> index.byUsage.firstOrNull { it.entry.key == key } }
    if (editing != null) {
        EditDialog(editing, app, onDismiss = { editingKey = null })
    }
    if (showHelp) {
        HelpDialog(onDismiss = { showHelp = false })
    }
}

@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onGo: () -> Unit,
    focusRequester: FocusRequester,
    menu: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = 56.dp)
                .padding(start = 20.dp, end = 4.dp),
        ) {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    hintLocales = LatinKeyboard,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { onGo() }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                "Search apps",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        inner()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
            )
            if (query.isNotEmpty()) {
                TextButton(onClick = { onQueryChange("") }) {
                    Text("✕", color = colors.onSurfaceVariant)
                }
            }
            menu()
        }
    }
}

@Composable
private fun MainMenu(
    autoKeyboard: Boolean,
    onAutoKeyboard: (Boolean) -> Unit,
    phoneSearch: NamePackStatus,
    onAddToPhoneSearch: () -> Unit,
    onRemoveFromPhoneSearch: () -> Unit,
    onHelp: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Text("⋮", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(if (phoneSearch.installed) "Update phone search" else "Add names to phone search") },
                enabled = !phoneSearch.working && (phoneSearch.installed || phoneSearch.wanted > 0),
                onClick = {
                    open = false
                    onAddToPhoneSearch()
                },
            )
            if (phoneSearch.installed) {
                DropdownMenuItem(
                    text = { Text("Remove from phone search") },
                    enabled = !phoneSearch.working,
                    onClick = {
                        open = false
                        onRemoveFromPhoneSearch()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text("Open keyboard automatically") },
                trailingIcon = { Checkbox(checked = autoKeyboard, onCheckedChange = null) },
                onClick = { onAutoKeyboard(!autoKeyboard) },
            )
            DropdownMenuItem(
                text = { Text("Help") },
                onClick = {
                    open = false
                    onHelp()
                },
            )
        }
    }
}

@Composable
private fun BrowseList(
    index: AppIndex,
    icons: IconCache,
    state: LazyListState,
    onEdit: (IndexedApp) -> Unit,
    top: @Composable () -> Unit,
) {
    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
        item(key = "top") { top() }
        item(key = "header") {
            Text(
                "All apps · ${index.alphabetical.size}",
                style = MaterialTheme.typography.labelLarge,
                color = Dim,
                modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 4.dp),
            )
        }
        items(index.alphabetical, key = { it.entry.key }) { item ->
            AppRow(item, icons, browseSubtitle(item), highlighted = false, onClick = { onEdit(item) })
        }
    }
}

@Composable
private fun ResultList(
    query: String,
    hits: List<Hit<IndexedApp>>,
    icons: IconCache,
    state: LazyListState,
    onEdit: (IndexedApp) -> Unit,
) {
    if (hits.isEmpty()) {
        Text(
            "No app matches “$query”.\nTap an app to give it a tag like “$query”.",
            color = Dim,
            modifier = Modifier.padding(24.dp),
        )
        return
    }
    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
        itemsIndexed(hits, key = { _, hit -> hit.item.entry.key }) { i, hit ->
            AppRow(
                hit.item,
                icons,
                matchSubtitle(hit),
                // Enter / Go edits the first result: show which one.
                highlighted = i == 0,
                onClick = { onEdit(hit.item) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(
    item: IndexedApp,
    icons: IconCache,
    subtitle: String?,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent)
            // Tap or long-press: both rename and tag the app; Sagasu never opens apps.
            .combinedClickable(onClick = onClick, onLongClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        AppIcon(item.entry, icons, 44.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.name,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Dim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Under each result: why it matched, when that isn't obvious from the name. */
private fun matchSubtitle(hit: Hit<IndexedApp>): String? {
    val item = hit.item
    val term = hit.match.term
    return when (term.kind) {
        TermKind.TAG -> "#" + term.text
        TermKind.ENGLISH -> term.text
        TermKind.PACKAGE -> item.entry.packageName
        TermKind.LABEL -> when {
            item.customName != null -> item.entry.label
            hit.match.viaRomaji -> term.romaji ?: term.latin
            else -> null
        }
        TermKind.NAME -> if (hit.match.viaRomaji) term.romaji ?: term.latin else null
    }
}

/** Under each app in the full list: its tags, its original name, or how to type it. */
private fun browseSubtitle(item: IndexedApp): String? = when {
    item.tags.isNotEmpty() -> item.tags.joinToString("  ") { "#$it" }
    item.customName != null -> item.entry.label
    else -> item.nameTerm.romaji
}
