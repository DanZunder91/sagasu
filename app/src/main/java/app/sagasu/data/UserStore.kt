package app.sagasu.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What the user set up, by [AppEntry.key]. */
data class UserData(
    val names: Map<String, String> = emptyMap(),
    val tags: Map<String, List<String>> = emptyMap(),
    val launches: Map<String, Int> = emptyMap(),
    val autoKeyboard: Boolean = true,
)

/** Custom names, tags, launch counts and settings, saved on the phone. */
class UserStore(context: Context) {

    private val prefs = context.getSharedPreferences("sagasu", Context.MODE_PRIVATE)
    private val _data = MutableStateFlow(read())
    val data: StateFlow<UserData> = _data.asStateFlow()

    /** Sets the name shown for the app; null or blank goes back to the app's own name. */
    @Synchronized
    fun setName(key: String, name: String?) {
        val clean = name?.trim()?.takeIf { it.isNotEmpty() }
        prefs.edit { if (clean == null) remove(NAME + key) else putString(NAME + key, clean) }
        _data.update { if (clean == null) it.copy(names = it.names - key) else it.copy(names = it.names + (key to clean)) }
    }

    @Synchronized
    fun setTags(key: String, tags: List<String>) {
        prefs.edit { if (tags.isEmpty()) remove(TAGS + key) else putString(TAGS + key, tags.joinToString("\n")) }
        _data.update { if (tags.isEmpty()) it.copy(tags = it.tags - key) else it.copy(tags = it.tags + (key to tags)) }
    }

    @Synchronized
    fun recordLaunch(key: String) {
        val count = (_data.value.launches[key] ?: 0) + 1
        prefs.edit { putInt(LAUNCHES + key, count) }
        _data.update { it.copy(launches = it.launches + (key to count)) }
    }

    @Synchronized
    fun setAutoKeyboard(enabled: Boolean) {
        prefs.edit { putBoolean(AUTO_KEYBOARD, enabled) }
        _data.update { it.copy(autoKeyboard = enabled) }
    }

    private fun read(): UserData {
        val names = HashMap<String, String>()
        val tags = HashMap<String, List<String>>()
        val launches = HashMap<String, Int>()
        for ((k, v) in prefs.all) {
            when {
                k.startsWith(NAME) && v is String -> names[k.removePrefix(NAME)] = v
                k.startsWith(TAGS) && v is String -> tags[k.removePrefix(TAGS)] = v.split('\n').filter { it.isNotBlank() }
                k.startsWith(LAUNCHES) && v is Int -> launches[k.removePrefix(LAUNCHES)] = v
            }
        }
        return UserData(names, tags, launches, prefs.getBoolean(AUTO_KEYBOARD, true))
    }

    companion object {
        private const val NAME = "name/"
        private const val TAGS = "tags/"
        private const val LAUNCHES = "launches/"
        private const val AUTO_KEYBOARD = "autoKeyboard"

        private val TAG_SEPARATORS = Regex("[\\s,、，;]+")

        /** "weather, rain　天気" -> [weather, rain, 天気]: spaces (also full-width) or commas. */
        fun parseTags(text: String): List<String> =
            text.split(TAG_SEPARATORS).filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
    }
}
