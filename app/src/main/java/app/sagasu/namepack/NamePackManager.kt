package app.sagasu.namepack

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import app.sagasu.data.AppIndex
import app.sagasu.data.AppRepository
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What the phone's own search knows of the user's names. */
data class NamePackStatus(
    /** Apps with a custom name or tags that the helper app has room for. */
    val wanted: Int = 0,
    /** Apps with a custom name or tags beyond the [NamePack.SLOTS] the helper app has. */
    val skipped: Int = 0,
    val installed: Boolean = false,
    /** The installed helper app has the current names and tags. */
    val upToDate: Boolean = true,
    /** Building or installing it right now. */
    val working: Boolean = false,
    /** The user said "Not now" to adding it. */
    val dismissed: Boolean = false,
)

/**
 * Builds the "Sagasu names" helper app from the user's names and tags, signs it and installs it,
 * each time the user saves a name or tags. Android asks before the first install; updates go
 * through without its question (Android 12+), though Play Protect may still ask to check each new
 * version.
 */
class NamePackManager(
    private val context: Context,
    private val repository: AppRepository,
    private val index: StateFlow<AppIndex>,
    private val scope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences("namepack", Context.MODE_PRIVATE)
    private val packageManager = context.packageManager
    private val main = Handler(Looper.getMainLooper())

    private val _status = MutableStateFlow(NamePackStatus())
    val status: StateFlow<NamePackStatus> = _status.asStateFlow()

    /** Sagasu is on screen, so Android's install confirmation can be shown. */
    @Volatile
    var visible = false

    private val busy = AtomicBoolean(false)

    /** Names changed during an update: update again when it is done. */
    @Volatile
    private var again = false

    /** Sent to the setting that lets Sagasu install apps; go on when the user comes back. */
    @Volatile
    private var waitingForPermission = false

    init {
        scope.launch { index.collect { refreshStatus() } }
    }

    /** "Add" or "Update", from the card or the menu. */
    fun add(activity: Context) {
        if (!packageManager.canRequestPackageInstalls()) {
            waitingForPermission = true
            toast("Allow Sagasu to install its helper app, then come back")
            activity.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null)),
            )
            return
        }
        update()
    }

    fun remove(activity: Context) {
        prefs.edit { putBoolean(DISMISSED, true) }
        activity.startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", NamePack.PACKAGE, null)))
    }

    fun dismiss() {
        prefs.edit { putBoolean(DISMISSED, true) }
        refreshStatus()
    }

    /**
     * The user saved a name or tags: put the change into the phone's search as soon as it has
     * reached the app list. The first time, this adds the helper app, unless the user said
     * "Not now" to it.
     */
    fun updateAfterEdit(activity: Context) {
        scope.launch {
            withTimeoutOrNull(2000) { index.drop(1).first() }
            val status = refreshStatus()
            val wanted = if (status.installed) !status.upToDate else status.wanted > 0 && !status.dismissed
            if (wanted) withContext(Dispatchers.Main) { add(activity) }
        }
    }

    fun onResume() {
        refreshStatus()
        if (waitingForPermission) {
            waitingForPermission = false
            if (packageManager.canRequestPackageInstalls()) update()
        }
    }

    fun refreshStatus(): NamePackStatus {
        val current = index.value
        // Until the app list is loaded, nothing can be compared: do not ask for an update.
        val plan = if (current === AppIndex.EMPTY) null else plan(current)
        val version = installedVersion()
        val status = NamePackStatus(
            wanted = plan?.items?.size ?: 0,
            skipped = plan?.skipped ?: 0,
            installed = version != null,
            upToDate = version == null || plan == null ||
                (version == prefs.getLong(INSTALLED_VERSION, -1) && prefs.getString(INSTALLED, null) == plan.fingerprint),
            working = busy.get(),
            dismissed = prefs.getBoolean(DISMISSED, false),
        )
        _status.value = status
        return status
    }

    private fun update() {
        if (!busy.compareAndSet(false, true)) {
            again = true
            return
        }
        refreshStatus()
        scope.launch(Dispatchers.IO) {
            try {
                buildAndInstall()
            } catch (e: Exception) {
                done()
                toast("Could not update the phone search: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    private fun buildAndInstall() {
        val plan = plan(index.value)
        val version = maxOf(installedVersion() ?: 0L, prefs.getLong(LAST_VERSION, 1L)) + 1
        val size = (108 * context.resources.displayMetrics.density).roundToInt().coerceIn(216, 432)
        val entries = plan.items.map { NamePack.Entry(it.slot, it.label, it.target, renderIcon(it.key, size)) }
        val template = context.assets.open(NamePack.TEMPLATE_ASSET).use { it.readBytes() }

        val dir = File(context.cacheDir, "namepack").apply { mkdirs() }
        val unsigned = File(dir, "unsigned.apk")
        val signed = File(dir, "sagasu-names.apk")
        unsigned.writeBytes(NamePack.build(template, entries, version.toInt()))
        val (key, certificate) = NamePackKey.get()
        NamePack.sign(unsigned, signed, key, certificate)
        unsigned.delete()

        val slots = NamePack.rememberSlots(plan.slots, storedSlots())
        prefs.edit {
            putLong(LAST_VERSION, version)
            putLong(PENDING_VERSION, version)
            putString(PENDING, plan.fingerprint)
            putInt(PENDING_COUNT, plan.items.size)
            prefs.all.keys.filter { it.startsWith(SLOT) }.forEach { remove(it) }
            slots.forEach { (app, slot) -> putInt(SLOT + app, slot) }
        }
        install(signed)
    }

    private fun install(apk: File) {
        val installer = packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(NamePack.PACKAGE)
            setSize(apk.length())
            // Updates of an app Sagasu installed need no confirmation (Android 12 and later).
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                // Android fills in the result, so the PendingIntent must be mutable.
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val result = PendingIntent.getBroadcast(context, id, Intent(context, InstallResultReceiver::class.java), flags)
                session.commit(result.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    /** Android's answer to an install, through [InstallResultReceiver]. */
    internal fun onInstallResult(intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (visible && confirm != null) {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } else {
                    // Never show Android's install question out of the blue: the card offers Update.
                    val session = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
                    runCatching { packageManager.packageInstaller.abandonSession(session) }
                    done()
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                prefs.edit {
                    putString(INSTALLED, prefs.getString(PENDING, null))
                    putLong(INSTALLED_VERSION, prefs.getLong(PENDING_VERSION, -1))
                    putBoolean(DISMISSED, false)
                }
                val count = prefs.getInt(PENDING_COUNT, 0)
                done(success = true)
                toast("Phone search updated: $count ${if (count == 1) "app" else "apps"}")
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                done()
                if (visible) toast("The phone search was not updated")
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                done()
                toast("An older “Sagasu names” app is in the way. Remove it (menu ⋮), then try again.")
            }
            else -> {
                done()
                toast("Could not install the helper app: ${message ?: "error $status"}")
            }
        }
    }

    private fun done(success: Boolean = false) {
        busy.set(false)
        val status = refreshStatus()
        if (again) {
            again = false
            if (success && !status.upToDate) update()
        }
    }

    private class Item(val key: String, val slot: Int, val label: String, val target: String)

    private class Plan(val items: List<Item>, val slots: Map<String, Int>, val skipped: Int) {
        val fingerprint = items.joinToString("\n") { "${it.slot}\t${it.label}\t${it.target}" }
    }

    private fun plan(index: AppIndex): Plan {
        // Personal apps only: the helper app cannot open apps in the work profile.
        val wanted = index.alphabetical.filter {
            !it.entry.isWorkProfile && (it.customName != null || it.tags.isNotEmpty())
        }
        val slots = NamePack.assignSlots(wanted.map { it.entry.key }, storedSlots())
        val items = wanted.mapNotNull { app ->
            val slot = slots[app.entry.key] ?: return@mapNotNull null
            Item(app.entry.key, slot, NamePack.label(app.name, app.tags), app.entry.component.flattenToShortString())
        }.sortedBy { it.slot }
        return Plan(items, slots, wanted.size - items.size)
    }

    private fun storedSlots(): Map<String, Int> =
        prefs.all.mapNotNull { (k, v) -> if (k.startsWith(SLOT) && v is Int) k.removePrefix(SLOT) to v else null }.toMap()

    @Suppress("DEPRECATION")
    private fun installedVersion(): Long? = try {
        packageManager.getPackageInfo(NamePack.PACKAGE, 0).longVersionCode
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    /**
     * The app's icon as the helper's icon picture. The helper's icons are adaptive icons with a
     * white background, and the picture is their full-size foreground layer: an adaptive icon is
     * drawn with both its layers, an old-style icon in the middle, on white.
     */
    private fun renderIcon(key: String, size: Int): ByteArray? = runCatching {
        val info = repository.activity(key) ?: return null
        val icon = info.getIcon(context.resources.displayMetrics.densityDpi) ?: return null
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (icon is AdaptiveIconDrawable) {
            for (layer in listOfNotNull(icon.background, icon.foreground)) {
                layer.setBounds(0, 0, size, size)
                layer.draw(canvas)
            }
        } else {
            canvas.drawColor(Color.WHITE)
            val inset = (size * 0.25f).roundToInt()
            icon.setBounds(inset, inset, size - inset, size - inset)
            icon.draw(canvas)
        }
        val png = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, png)
        bitmap.recycle()
        png.toByteArray()
    }.getOrNull()

    private fun toast(text: String) {
        main.post { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
    }

    private companion object {
        const val SLOT = "slot/"
        const val INSTALLED = "installed"
        const val INSTALLED_VERSION = "installedVersion"
        const val PENDING = "pending"
        const val PENDING_VERSION = "pendingVersion"
        const val PENDING_COUNT = "pendingCount"
        const val LAST_VERSION = "lastVersion"
        const val DISMISSED = "dismissed"
    }
}
