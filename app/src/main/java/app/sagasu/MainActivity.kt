package app.sagasu

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.sagasu.ui.SagasuTheme
import app.sagasu.ui.SearchScreen

/**
 * The search screen. Works three ways: opened from its icon like any app, as the home screen
 * (Menu > Set as home screen), or from the assist gesture where the phone offers it.
 */
class MainActivity : ComponentActivity() {

    private val signals = ScreenSignals()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        signals.isHome = intent.isHome()
        val app = application as SagasuApp
        setContent {
            SagasuTheme {
                SearchScreen(app, signals)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home pressed while Sagasu is showing: start a fresh search.
        signals.isHome = intent.isHome()
        signals.resets++
    }

    override fun onStart() {
        super.onStart()
        (application as SagasuApp).repository.refresh()
    }

    override fun onResume() {
        super.onResume()
        signals.resumes++
    }

    override fun onStop() {
        super.onStop()
        // Coming back after opening an app should show an empty search, not the last one.
        if (!isChangingConfigurations) signals.resets++
    }

    private fun Intent?.isHome() = this?.hasCategory(Intent.CATEGORY_HOME) == true
}

/** Activity events the Compose screen reacts to. */
class ScreenSignals {
    /** Sagasu is the home screen: Back must not close it. */
    var isHome by mutableStateOf(false)

    /** Bumped on every resume: focus the search field. */
    var resumes by mutableIntStateOf(0)

    /** Bumped when the search should be cleared. */
    var resets by mutableIntStateOf(0)
}
