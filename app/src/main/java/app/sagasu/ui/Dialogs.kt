package app.sagasu.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sagasu.SagasuApp
import app.sagasu.data.IndexedApp
import app.sagasu.data.UserStore
import app.sagasu.search.TermKind
import app.sagasu.search.TextForms

/** Tap on an app: rename it and give it search tags. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditDialog(item: IndexedApp, app: SagasuApp, onDismiss: () -> Unit) {
    val entry = item.entry
    var name by rememberSaveable(entry.key) { mutableStateOf(item.customName.orEmpty()) }
    var tagsText by rememberSaveable(entry.key) { mutableStateOf(item.tags.joinToString(" ")) }
    val tags = UserStore.parseTags(tagsText)
    val labelTerm = remember(entry.label) { app.engine.term(TermKind.LABEL, entry.label) }
    val hasKanji = labelTerm.latin.any { it.code >= 0x80 }
    val suggestions = remember(item) { suggestTags(item) }
        .filter { s -> tags.none { it.equals(s, ignoreCase = true) } }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { AppIcon(entry, app.repository.icons, 48.dp) },
        title = { Text(entry.label, textAlign = TextAlign.Center) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(entry.packageName, style = MaterialTheme.typography.bodySmall, color = muted)
                val romaji = labelTerm.romaji
                if (romaji != null) {
                    Text("Already found by typing “$romaji”", style = MaterialTheme.typography.bodySmall, color = muted)
                } else if (hasKanji) {
                    Text("Kanji names need a tag to be found in romaji.", style = MaterialTheme.typography.bodySmall, color = muted)
                }
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text(entry.label) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Search tags") },
                    supportingText = { Text("Words that find this app, separated by spaces") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        hintLocales = LatinKeyboard,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (suggestions.isNotEmpty()) {
                    Text(
                        "Suggestions",
                        style = MaterialTheme.typography.labelLarge,
                        color = muted,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        suggestions.forEach { s ->
                            SuggestionChip(
                                onClick = { tagsText = (tags + s).joinToString(" ") },
                                label = { Text(s) },
                            )
                        }
                    }
                }
                TextButton(
                    onClick = {
                        app.repository.openAppInfo(entry)
                        onDismiss()
                    },
                    modifier = Modifier.padding(top = 8.dp),
                ) { Text("App info") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                app.userStore.setName(entry.key, name.takeIf { it.trim() != entry.label })
                app.userStore.setTags(entry.key, tags)
                // Put the new name into the phone's own search too.
                app.namePack.updateAfterEdit(context)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/** Tag ideas from the app's English name and package name (e.g. "weather", "forecast"). */
private fun suggestTags(item: IndexedApp): List<String> {
    val out = LinkedHashSet<String>()
    item.entry.englishLabel?.let { english ->
        TextForms.words(english).map { it.lowercase() }.filter { it.length >= 2 }.forEach(out::add)
    }
    item.entry.packageWords.split(' ').filter { it.isNotEmpty() }.forEach(out::add)
    return out.take(8)
}

@Composable
fun HelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
        title = { Text("How Sagasu finds apps") },
        text = {
            Text(
                """
                • Type in Latin letters. Katakana and hiragana names are found automatically: カメラ → “kamera”, スーパー → “supa” or “suupaa”.

                • Apps are also found by their English name and their package name: 設定 → “settings”.

                • Tap an app to rename it or add search tags. Kanji names need a tag, e.g. 天気予報 → “tenki”.

                • Press Enter (Go) to edit the first result.

                • Your names and tags also go into the phone's own search: Menu ⋮ → Add names to phone search. Sagasu adds a small “Sagasu names” helper app with an icon for each app you renamed or tagged, and keeps it up to date.
                """.trimIndent(),
            )
        },
    )
}
