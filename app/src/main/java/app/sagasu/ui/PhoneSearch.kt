package app.sagasu.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.sagasu.namepack.NamePack
import app.sagasu.namepack.NamePackStatus

/** Whether the phone-search card has something to say. */
fun NamePackStatus.needsCard(): Boolean = when {
    working -> true
    installed -> !upToDate
    else -> wanted > 0 && !dismissed
}

/** Offers to put the user's names into the phone's own search, or to bring it up to date. */
@Composable
fun PhoneSearchCard(status: NamePackStatus, onAdd: () -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val apps = if (status.wanted == 1) "1 app" else "${status.wanted} apps"
    val (title, body) = when {
        status.working -> "Updating the phone search…" to "This takes a few seconds."
        status.installed -> "The phone search has old names" to
            "Update the “Sagasu names” helper app to match your names and tags."
        else -> "Find your names in the phone search too" to
            "Sagasu adds a small “Sagasu names” app with an icon for each app you renamed or " +
            "tagged ($apps). The phone's own search then finds them by your names. Android asks " +
            "you to allow it once."
    }
    val full = if (status.skipped > 0) " Only the first ${NamePack.SLOTS} fit." else ""
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            Text(
                body + full,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, end = 12.dp),
            )
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (!status.working) {
                    if (!status.installed) TextButton(onClick = onDismiss) { Text("Not now") }
                    TextButton(onClick = onAdd) { Text(if (status.installed) "Update" else "Add") }
                }
            }
        }
    }
}
