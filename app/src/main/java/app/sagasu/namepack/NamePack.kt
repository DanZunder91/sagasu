package app.sagasu.namepack

import com.android.apksig.ApkSigner
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * The "Sagasu names" helper app: launcher icons with the names you gave your apps, so the phone's
 * own search finds them. Built on the phone from a template with [SLOTS] disabled icons (see the
 * namepack module): each icon in use gets a label, a picture and the app it opens.
 */
object NamePack {
    const val PACKAGE = "app.sagasu.names"
    const val SLOTS = 50
    const val TEMPLATE_ASSET = "namepack-template.apk"

    /** Longest label written into the helper app; launchers cut long names anyway. */
    const val MAX_LABEL = 60

    fun slotId(slot: Int) = "S%02d".format(slot)
    private fun placeholder(slot: Int) = "@@SAGASU_SLOT_%02d@@".format(slot)
    private val ICON_FILE = Regex("res/drawable[^/]*/s(\\d\\d)\\.png")

    /** One icon of the helper app. */
    class Entry(
        val slot: Int,
        /** The name shown under the icon and found by the phone's search. */
        val label: String,
        /** The app the icon opens, as "package/activity". */
        val target: String,
        /** The icon picture: a full 108dp adaptive-icon layer as PNG, or null for a blank one. */
        val iconPng: ByteArray?,
    )

    /**
     * Gives each app a slot, keeping the slot it had before, so that an icon the user put on the
     * home screen keeps opening the same app. A new app takes a slot that no app in [previous]
     * had, and only when those run out one left by an app that is gone. Apps beyond [slots] get
     * none.
     */
    fun assignSlots(keys: List<String>, previous: Map<String, Int>, slots: Int = SLOTS): Map<String, Int> {
        val result = LinkedHashMap<String, Int>()
        val taken = HashSet<Int>()
        for (key in keys) {
            val slot = previous[key] ?: continue
            if (slot in 0 until slots && taken.add(slot)) result[key] = slot
        }
        val reserved = previous.values.toSet()
        val open = (0 until slots).filter { it !in taken }
        val free = open.filter { it !in reserved } + open.filter { it in reserved }
        var next = 0
        for (key in keys) {
            if (key in result) continue
            if (next >= free.size) break
            result[key] = free[next++]
        }
        return result
    }

    /** What to remember after [assignSlots]: the new slots, and the old ones still free. */
    fun rememberSlots(assigned: Map<String, Int>, previous: Map<String, Int>): Map<String, Int> {
        val used = assigned.values.toSet()
        return assigned + previous.filter { (key, slot) -> key !in assigned && slot !in used }
    }

    /** "天気予報 tenki weather": the name plus the tags, on one line, short enough for a launcher. */
    fun label(name: String, tags: List<String>): String =
        (listOf(name) + tags).joinToString(" ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(MAX_LABEL)
            .ifEmpty { "?" }

    /**
     * The helper app with [entries] filled in, unsigned. Every other slot is disabled, so an empty
     * list gives a helper app without icons.
     */
    fun build(template: ByteArray, entries: List<Entry>, versionCode: Int): ByteArray {
        val bySlot = entries.associateBy { it.slot }
        require(bySlot.size == entries.size) { "Two entries share a slot" }
        require(bySlot.keys.all { it in 0 until SLOTS }) { "Slot out of range" }

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            var targetsWritten = false
            ZipInputStream(template.inputStream()).use { input ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val original = input.readBytes()
                    val name = entry.name
                    // The template is unsigned, but never carry an old signature into a new APK.
                    if (name.startsWith("META-INF/") && SIGNATURE_FILE.matches(name)) continue
                    val data = when {
                        name == "AndroidManifest.xml" -> manifest(original, bySlot, versionCode)
                        name == "assets/targets.txt" -> targets(entries).also { targetsWritten = true }
                        else -> ICON_FILE.matchEntire(name)
                            ?.let { bySlot[it.groupValues[1].toInt()]?.iconPng }
                            ?: original
                    }
                    zip.putEntry(name, data, stored = entry.method == ZipEntry.STORED)
                }
            }
            if (!targetsWritten) zip.putEntry("assets/targets.txt", targets(entries), stored = false)
        }
        return out.toByteArray()
    }

    /**
     * Signs [unsigned] into [signed] (APK Signature Scheme v2, enough from Android 7) and aligns
     * the uncompressed entries, as Android requires.
     */
    fun sign(unsigned: File, signed: File, key: PrivateKey, certificate: X509Certificate) {
        val signer = ApkSigner.SignerConfig.Builder("sagasu", key, listOf(certificate)).build()
        ApkSigner.Builder(listOf(signer))
            .setInputApk(unsigned)
            .setOutputApk(signed)
            .setMinSdkVersion(29)
            .setV1SigningEnabled(false)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(false)
            .setV4SigningEnabled(false)
            .build()
            .sign()
    }

    private val SIGNATURE_FILE = Regex("META-INF/([^/]+\\.(SF|RSA|DSA|EC)|MANIFEST\\.MF)")

    private fun manifest(original: ByteArray, bySlot: Map<Int, Entry>, versionCode: Int): ByteArray {
        val xml = BinaryXml(original)
        for (slot in 0 until SLOTS) {
            val entry = bySlot[slot]
            if (entry != null) {
                check(xml.replaceString(placeholder(slot), entry.label) == 1) { "Placeholder of slot $slot not found" }
            }
            xml.setEnabled("activity-alias", "." + slotId(slot), entry != null)
        }
        xml.setVersionCode(versionCode)
        return xml.toByteArray()
    }

    private fun targets(entries: List<Entry>): ByteArray =
        entries.sortedBy { it.slot }
            .joinToString("") { slotId(it.slot) + "\t" + it.target + "\n" }
            .toByteArray(Charsets.UTF_8)

    private fun ZipOutputStream.putEntry(name: String, data: ByteArray, stored: Boolean) {
        val entry = ZipEntry(name)
        if (stored) {
            entry.method = ZipEntry.STORED
            entry.size = data.size.toLong()
            entry.compressedSize = data.size.toLong()
            entry.crc = CRC32().apply { update(data) }.value
        } else {
            entry.method = ZipEntry.DEFLATED
        }
        putNextEntry(entry)
        write(data)
        closeEntry()
    }
}
