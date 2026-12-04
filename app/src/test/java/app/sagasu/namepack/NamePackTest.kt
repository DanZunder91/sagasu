package app.sagasu.namepack

import com.android.apksig.ApkVerifier
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.util.Date
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs against the real template APK built from the namepack module. */
class NamePackTest {

    private val template = File(System.getProperty("namepack.template")!!).readBytes()

    private fun zipEntries(apk: ByteArray): Map<String, Pair<ByteArray, Int>> {
        val result = LinkedHashMap<String, Pair<ByteArray, Int>>()
        ZipInputStream(apk.inputStream()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                result[e.name] = zip.readBytes() to e.method
            }
        }
        return result
    }

    private fun manifest(apk: ByteArray) = BinaryXml(zipEntries(apk).getValue("AndroidManifest.xml").first)

    private fun slot(aliases: List<Map<String, String>>, slot: Int) =
        aliases.single { it.getValue("name").endsWith("." + NamePack.slotId(slot)) }

    @Test fun templateHasAllSlotsDisabled() {
        val aliases = manifest(template).attributesOf("activity-alias")
        assertEquals(NamePack.SLOTS, aliases.size)
        assertTrue(aliases.all { it["enabled"] == "false" })
        assertEquals("@@SAGASU_SLOT_07@@", slot(aliases, 7)["label"])
    }

    @Test fun binaryXmlSurvivesARoundTrip() {
        val original = manifest(template)
        val again = BinaryXml(original.toByteArray())
        assertEquals(original.attributesOf("activity-alias"), again.attributesOf("activity-alias"))
        assertEquals(original.attributesOf("manifest"), again.attributesOf("manifest"))
    }

    @Test fun fillsTheSlotsInUse() {
        val icon = byteArrayOf(1, 2, 3)
        val apk = NamePack.build(
            template,
            listOf(
                NamePack.Entry(0, "kamera", "com.example.camera/.Main", icon),
                NamePack.Entry(7, "天気予報 tenki", "com.example.weather/.Main", null),
            ),
            versionCode = 42,
        )
        val xml = manifest(apk)
        val aliases = xml.attributesOf("activity-alias")
        assertEquals("kamera", slot(aliases, 0)["label"])
        assertEquals("true", slot(aliases, 0)["enabled"])
        assertEquals("天気予報 tenki", slot(aliases, 7)["label"])
        assertEquals("true", slot(aliases, 7)["enabled"])
        assertEquals("false", slot(aliases, 1)["enabled"])
        assertEquals("@@SAGASU_SLOT_01@@", slot(aliases, 1)["label"])
        assertEquals("42", xml.attributesOf("manifest").single()["versionCode"])

        val files = zipEntries(apk)
        val originals = zipEntries(template)
        assertEquals(
            "S00\tcom.example.camera/.Main\nS07\tcom.example.weather/.Main\n",
            String(files.getValue("assets/targets.txt").first),
        )
        assertArrayEquals(icon, files.getValue("res/drawable-nodpi-v4/s00.png").first)
        assertArrayEquals(
            originals.getValue("res/drawable-nodpi-v4/s07.png").first,
            files.getValue("res/drawable-nodpi-v4/s07.png").first,
        )
        // Uncompressed entries (resources.arsc) must stay uncompressed for Android to install the APK.
        assertEquals(ZipEntry.STORED, files.getValue("resources.arsc").second)
        assertEquals(originals.keys, files.keys)
    }

    @Test fun emptyPackHasNoIcons() {
        val aliases = manifest(NamePack.build(template, emptyList(), versionCode = 2)).attributesOf("activity-alias")
        assertTrue(aliases.all { it["enabled"] == "false" })
    }

    @Test fun appsKeepTheirSlots() {
        val first = NamePack.assignSlots(listOf("a", "b", "c"), emptyMap())
        assertEquals(mapOf("a" to 0, "b" to 1, "c" to 2), first)
        // "b" gone, "d" new: "c" stays on 2 and "d" takes a fresh slot, keeping 1 for "b".
        val second = NamePack.assignSlots(listOf("a", "c", "d"), first)
        assertEquals(mapOf("a" to 0, "c" to 2, "d" to 3), second)
        val remembered = NamePack.rememberSlots(second, first)
        assertEquals(mapOf("a" to 0, "c" to 2, "d" to 3, "b" to 1), remembered)
        assertEquals(1, NamePack.assignSlots(listOf("a", "b", "c", "d"), remembered)["b"])
        // No fresh slot left: "d" takes the one "b" left behind.
        assertEquals(mapOf("a" to 0, "c" to 2, "d" to 1), NamePack.assignSlots(listOf("a", "c", "d"), first, slots = 3))
        // More apps than slots: the extra ones get none.
        assertEquals(2, NamePack.assignSlots(listOf("a", "b", "c"), emptyMap(), slots = 2).size)
    }

    @Test fun labelIsTheNameAndTags() {
        assertEquals("天気予報 tenki weather", NamePack.label("天気予報", listOf("tenki", "weather")))
        assertEquals("kamera", NamePack.label("  kamera\n", emptyList()))
        assertEquals(NamePack.MAX_LABEL, NamePack.label("x".repeat(100), emptyList()).length)
    }

    /**
     * Signs a helper app with a throwaway key and verifies it as Android would. The result stays in
     * build/namepack-test for trying on an emulator: "tenki" opens the fixture's 天気予報 entry
     * and "settei settings" opens Settings.
     */
    @Test fun signedHelperAppVerifies() {
        val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = X500Name("CN=Sagasu test")
        val now = System.currentTimeMillis()
        val certificate = JcaX509CertificateConverter().getCertificate(
            JcaX509v3CertificateBuilder(name, BigInteger.ONE, Date(now - 86_400_000), Date(now + 86_400_000L * 3650), name, keys.public)
                .build(JcaContentSignerBuilder("SHA256withRSA").build(keys.private)),
        )
        val dir = File(System.getProperty("namepack.testOutput")!!).apply { mkdirs() }
        val unsigned = File(dir, "names-unsigned.apk")
        val signed = File(dir, "names-signed.apk")
        unsigned.writeBytes(
            NamePack.build(
                template,
                listOf(
                    NamePack.Entry(0, "tenki", "jp.example.fixture/.WeatherForecast", null),
                    NamePack.Entry(1, "settei settings", "com.android.settings/.Settings", null),
                ),
                versionCode = 2,
            ),
        )
        NamePack.sign(unsigned, signed, keys.private, certificate)

        val result = ApkVerifier.Builder(signed).build().verify()
        assertTrue(result.errors.toString(), result.isVerified)
        assertTrue(result.isVerifiedUsingV2Scheme)
    }
}
