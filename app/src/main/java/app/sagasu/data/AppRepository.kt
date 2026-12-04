package app.sagasu.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import app.sagasu.namepack.NamePack
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One launchable app (one launcher entry, so an app with two icons gives two entries). */
data class AppEntry(
    /** Stable id for the user's names, tags and launch counts: component and profile. */
    val key: String,
    val component: ComponentName,
    val user: UserHandle,
    /** The name the phone shows. */
    val label: String,
    /** The English name, when it differs from [label]. */
    val englishLabel: String?,
    /** Words from the package name, e.g. "city maps" for org.example.city_maps. */
    val packageWords: String,
    val isWorkProfile: Boolean,
) {
    val packageName: String get() = component.packageName
}

/** Every launchable app on the phone (all profiles), kept up to date. */
class AppRepository(private val context: Context, scope: CoroutineScope) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private val activities = ConcurrentHashMap<String, LauncherActivityInfo>()

    /** English labels by component, APK path and locale; "" when there is none. */
    private val englishLabels = ConcurrentHashMap<String, String>()

    private val refreshRequests = MutableStateFlow(0)

    val icons = IconCache(this)

    init {
        scope.launch { refreshRequests.collectLatest { load() } }
        launcherApps.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) = changed(packageName)
            override fun onPackageAdded(packageName: String, user: UserHandle) = changed(packageName)
            override fun onPackageChanged(packageName: String, user: UserHandle) = changed(packageName)
            override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
                packageNames.forEach(::changed)
            override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
                packageNames.forEach(::changed)
        }, Handler(Looper.getMainLooper()))
    }

    /** Reloads the app list in the background. Cheap: English names are cached. */
    fun refresh() = refreshRequests.update { it + 1 }

    fun activity(key: String): LauncherActivityInfo? = activities[key]

    fun openAppInfo(entry: AppEntry): Boolean = try {
        launcherApps.startAppDetailsActivity(entry.component, entry.user, null, null)
        true
    } catch (e: Exception) {
        false
    }

    private fun changed(packageName: String) {
        icons.evict(packageName)
        refresh()
    }

    private suspend fun load() {
        val self = context.packageName
        val me = Process.myUserHandle()
        val found = ArrayList<Pair<LauncherActivityInfo, UserHandle>>()
        for (user in userManager.userProfiles) {
            val list = runCatching { launcherApps.getActivityList(null, user) }.getOrNull().orEmpty()
            for (info in list) {
                // Sagasu itself and its helper app, whose icons stand for other apps.
                val pkg = info.componentName.packageName
                if (pkg != self && pkg != NamePack.PACKAGE) found += info to user
            }
        }

        val locale = context.resources.configuration.locales[0].toLanguageTag()
        val keys = found.map { (info, user) -> keyFor(info.componentName, user) }
        val labels = found.map { (info, _) -> info.label?.toString()?.trim().orEmpty() }
        activities.clear()
        found.forEachIndexed { i, (info, _) -> activities[keys[i]] = info }

        fun entries() = found.mapIndexed { i, (info, user) ->
            val english = englishLabels[englishKey(info, locale)]?.takeIf {
                it.isNotEmpty() && !it.equals(labels[i], ignoreCase = true)
            }
            AppEntry(
                key = keys[i],
                component = info.componentName,
                user = user,
                label = labels[i].ifEmpty { info.componentName.packageName },
                englishLabel = english,
                packageWords = packageWords(info.componentName.packageName),
                isWorkProfile = user != me,
            )
        }

        // Show the list at once, then add English names, which need each app's resources.
        _apps.value = entries()
        var added = false
        for ((info, _) in found) {
            val k = englishKey(info, locale)
            if (englishLabels.containsKey(k)) continue
            currentCoroutineContext().ensureActive()
            englishLabels[k] = loadEnglishLabel(info).orEmpty()
            added = true
        }
        if (added) _apps.value = entries()
    }

    private fun keyFor(component: ComponentName, user: UserHandle) =
        component.flattenToShortString() + "#" + userManager.getSerialNumberForUser(user)

    /** The APK path changes on every update, so an updated app's name is read again. */
    private fun englishKey(info: LauncherActivityInfo, locale: String) =
        info.componentName.flattenToShortString() + "|" + info.applicationInfo.sourceDir + "|" + locale

    private fun loadEnglishLabel(info: LauncherActivityInfo): String? = try {
        val appInfo = info.applicationInfo
        val activity = runCatching { context.packageManager.getActivityInfo(info.componentName, 0) }.getOrNull()
        // A fixed (non-localized) label is the same in every language: nothing to add.
        val labelRes = when {
            activity?.nonLocalizedLabel != null -> 0
            activity != null && activity.labelRes != 0 -> activity.labelRes
            appInfo.nonLocalizedLabel != null -> 0
            else -> appInfo.labelRes
        }
        if (labelRes == 0) {
            null
        } else {
            val config = Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) }
            context.createPackageContext(appInfo.packageName, 0)
                .createConfigurationContext(config)
                .resources.getText(labelRes)?.toString()?.trim()
        }
    } catch (e: Exception) {
        null
    }

    private companion object {
        /** Package name parts that say nothing about the app. */
        val PACKAGE_NOISE = setOf(
            "com", "jp", "co", "ne", "or", "ac", "go", "net", "org", "io", "www",
            "android", "app", "apps", "application", "mobile", "inc", "ltd", "corp",
            "release", "prod", "client", "main",
        )

        fun packageWords(packageName: String): String =
            packageName.lowercase(Locale.ROOT)
                .split('.', '_', '-')
                .filter { it.length >= 3 && it !in PACKAGE_NOISE }
                .distinct()
                .joinToString(" ")
    }
}
