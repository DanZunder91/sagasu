package app.sagasu

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import app.sagasu.ui.SagasuTheme
import app.sagasu.ui.SearchScreen

/**
 * The search screen, opened from its icon like any app. Tapping an app renames or tags it;
 * Sagasu never opens other apps.
 */
class MainActivity : ComponentActivity() {

    private val signals = ScreenSignals()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val app = application as SagasuApp
        setContent {
            SagasuTheme {
                SearchScreen(app, signals)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Icon tapped again while Sagasu is showing: start a fresh search.
        signals.resets++
    }

    override fun onStart() {
        super.onStart()
        val app = application as SagasuApp
        app.repository.refresh()
        app.namePack.visible = true
    }

    override fun onResume() {
        super.onResume()
        signals.resumes++
        (application as SagasuApp).namePack.onResume()
    }

    override fun onStop() {
        super.onStop()
        (application as SagasuApp).namePack.visible = false
        // Coming back later should show an empty search, not the last one.
        if (!isChangingConfigurations) signals.resets++
    }
}

/** Activity events the Compose screen reacts to. */
class ScreenSignals {
    /** Bumped on every resume: focus the search field. */
    var resumes by mutableIntStateOf(0)

    /** Bumped when the search should be cleared. */
    var resets by mutableIntStateOf(0)
}
