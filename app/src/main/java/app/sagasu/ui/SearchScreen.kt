package app.sagasu.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import app.sagasu.search.Hit
import app.sagasu.search.TermKind

private val Dim = Color.White.copy(alpha = 0.7f)

@Composable
fun SearchScreen(app: SagasuApp, signals: ScreenSignals) {
    val index by app.index.collectAsState()
    val settings by app.userStore.data.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var editingKey by rememberSaveable { mutableStateOf<String?>(null) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val icons = app.repository.icons

    val hits = remember(query, index) { index.search(app.engine, query) }

    fun open(item: IndexedApp) {
        if (!app.launch(item.entry)) {
            Toast.makeText(context, "Could not open ${item.name}", Toast.LENGTH_SHORT).show()
        }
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
    // As the home screen there is nothing to go back to.
    BackHandler(enabled = query.isEmpty() && signals.isHome) {}

    Box(
        Modifier
            .fillMaxSize()
            .background(Scrim),
    ) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            SearchBar(
                query = query,
                onQueryChange = { query = it },
                onGo = { hits.firstOrNull()?.let { open(it.item) } },
                focusRequester = focusRequester,
            ) {
                MainMenu(
                    autoKeyboard = settings.autoKeyboard,
                    onAutoKeyboard = app.userStore::setAutoKeyboard,
                    onHelp = { showHelp = true },
                )
            }
            if (query.isBlank()) {
                BrowseList(index, icons, listState, onOpen = ::open, onEdit = { editingKey = it.entry.key })
            } else {
                ResultList(query, hits, icons, listState, onOpen = ::open, onEdit = { editingKey = it.entry.key })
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
private fun MainMenu(autoKeyboard: Boolean, onAutoKeyboard: (Boolean) -> Unit, onHelp: () -> Unit) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Text("⋮", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Set as home screen") },
                onClick = {
                    open = false
                    openHomeSettings(context)
                },
            )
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
    onOpen: (IndexedApp) -> Unit,
    onEdit: (IndexedApp) -> Unit,
) {
    val frequent = remember(index) { index.frequent(5) }
    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
        if (frequent.isNotEmpty()) {
            item(key = "frequent") { FrequentRow(frequent, icons, onOpen, onEdit) }
        }
        item(key = "header") {
            Text(
                "All apps · ${index.alphabetical.size}",
                style = MaterialTheme.typography.labelLarge,
                color = Dim,
                modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 4.dp),
            )
        }
        items(index.alphabetical, key = { it.entry.key }) { item ->
            AppRow(item, icons, browseSubtitle(item), highlighted = false, onClick = { onOpen(item) }, onLongClick = { onEdit(item) })
        }
    }
}

@Composable
private fun ResultList(
    query: String,
    hits: List<Hit<IndexedApp>>,
    icons: IconCache,
    state: LazyListState,
    onOpen: (IndexedApp) -> Unit,
    onEdit: (IndexedApp) -> Unit,
) {
    if (hits.isEmpty()) {
        Text(
            "No app matches “$query”.\nLong-press an app to give it a tag like “$query”.",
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
                // Enter / Go opens the first result: show which one.
                highlighted = i == 0,
                onClick = { onOpen(hit.item) },
                onLongClick = { onEdit(hit.item) },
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
    onLongClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FrequentRow(
    apps: List<IndexedApp>,
    icons: IconCache,
    onOpen: (IndexedApp) -> Unit,
    onEdit: (IndexedApp) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.SpaceEvenly,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        apps.forEach { item ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .combinedClickable(onClick = { onOpen(item) }, onLongClick = { onEdit(item) })
                    .padding(vertical = 8.dp),
            ) {
                AppIcon(item.entry, icons, 52.dp)
                Spacer(Modifier.height(6.dp))
                Text(
                    item.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        repeat(5 - apps.size) { Spacer(Modifier.weight(1f)) }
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

private fun openHomeSettings(context: Context) {
    for (action in listOf(Settings.ACTION_HOME_SETTINGS, Settings.ACTION_SETTINGS)) {
        try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (e: ActivityNotFoundException) {
            // Try the next one.
        }
    }
}
