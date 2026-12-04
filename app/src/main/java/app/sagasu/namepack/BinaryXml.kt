package app.sagasu.namepack

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Minimal editor for Android binary XML, the compiled AndroidManifest.xml inside an APK. It can
 * replace strings of the string pool and the values of integer and boolean attributes: enough to
 * fill in the "Sagasu names" template, whose labels are unique placeholder strings.
 *
 * Format: a RES_XML_TYPE header, a string pool chunk, then the XML tree chunks, which refer to
 * strings by index. Replacing a string only rewrites the pool; the tree chunks stay as they are
 * apart from the attribute values set in place.
 */
class BinaryXml(bytes: ByteArray) {

    private val strings: MutableList<String>
    private val utf8: Boolean
    private val poolFlags: Int
    /** Every chunk after the string pool, edited in place. */
    private val tree: ByteArray

    init {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(buf.getShort(0).toInt() == RES_XML_TYPE) { "Not an Android binary XML file" }
        val headerSize = buf.getShort(2).toInt()
        val pool = headerSize
        require(buf.getShort(pool).toInt() == RES_STRING_POOL_TYPE) { "Binary XML without a string pool" }
        val poolHeaderSize = buf.getShort(pool + 2).toInt()
        val poolSize = buf.getInt(pool + 4)
        val count = buf.getInt(pool + 8)
        val styleCount = buf.getInt(pool + 12)
        require(styleCount == 0) { "Styled strings are not supported" }
        poolFlags = buf.getInt(pool + 16)
        utf8 = poolFlags and UTF8_FLAG != 0
        val stringsStart = pool + buf.getInt(pool + 20)
        strings = MutableList(count) { i ->
            val offset = buf.getInt(pool + poolHeaderSize + 4 * i)
            if (utf8) readUtf8(buf, stringsStart + offset) else readUtf16(buf, stringsStart + offset)
        }
        tree = bytes.copyOfRange(pool + poolSize, bytes.size)
    }

    /** Replaces every string equal to [old] with [new]; returns how many were replaced. */
    fun replaceString(old: String, new: String): Int {
        var n = 0
        for (i in strings.indices) if (strings[i] == old) {
            strings[i] = new
            n++
        }
        return n
    }

    /** Sets the integer value of `<manifest android:versionCode>`. */
    fun setVersionCode(versionCode: Int) {
        val n = setAttribute("manifest", "versionCode", versionCode, TYPE_INT_DEC) { true }
        check(n == 1) { "versionCode not found" }
    }

    /** Enables or disables the component whose android:name ends with [nameSuffix], e.g. ".S07". */
    fun setEnabled(element: String, nameSuffix: String, enabled: Boolean) {
        val n = setAttribute(element, "enabled", if (enabled) -1 else 0, TYPE_INT_BOOLEAN) { names ->
            names["name"]?.endsWith(nameSuffix) == true
        }
        check(n == 1) { "No <$element> named *$nameSuffix with android:enabled" }
    }

    /** The attributes of every [element], as text: for checking a result in tests. */
    fun attributesOf(element: String): List<Map<String, String>> {
        val result = ArrayList<Map<String, String>>()
        forEachElement { name, attrs ->
            if (name == element) {
                result += attrs.associate { a ->
                    a.name to when (a.type) {
                        TYPE_STRING -> strings[a.data]
                        TYPE_INT_BOOLEAN -> (a.data != 0).toString()
                        else -> a.data.toString()
                    }
                }
            }
        }
        return result
    }

    fun toByteArray(): ByteArray {
        val pool = writeStringPool()
        val total = 8 + pool.size + tree.size
        val out = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        out.putShort(RES_XML_TYPE.toShort()).putShort(8).putInt(total)
        out.put(pool).put(tree)
        return out.array()
    }

    private class Attribute(val offset: Int, val name: String, val type: Int, val data: Int)

    private fun setAttribute(
        element: String,
        attribute: String,
        value: Int,
        type: Int,
        where: (Map<String, String?>) -> Boolean,
    ): Int {
        val buf = ByteBuffer.wrap(tree).order(ByteOrder.LITTLE_ENDIAN)
        var n = 0
        forEachElement { name, attrs ->
            if (name != element) return@forEachElement
            val stringValues = attrs.associate { it.name to if (it.type == TYPE_STRING) strings[it.data] else null }
            if (!where(stringValues)) return@forEachElement
            val target = attrs.firstOrNull { it.name == attribute } ?: return@forEachElement
            // Typed value: size (2), res0 (1), dataType (1), data (4), after ns, name and rawValue.
            buf.put(target.offset + 15, type.toByte())
            buf.putInt(target.offset + 16, value)
            n++
        }
        return n
    }

    private fun forEachElement(action: (name: String, attributes: List<Attribute>) -> Unit) {
        val buf = ByteBuffer.wrap(tree).order(ByteOrder.LITTLE_ENDIAN)
        var chunk = 0
        while (chunk + 8 <= tree.size) {
            val type = buf.getShort(chunk).toInt() and 0xFFFF
            val headerSize = buf.getShort(chunk + 2).toInt() and 0xFFFF
            val size = buf.getInt(chunk + 4)
            require(size >= 8 && chunk + size <= tree.size) { "Broken chunk at $chunk" }
            if (type == RES_XML_START_ELEMENT_TYPE) {
                val ext = chunk + headerSize
                val name = strings[buf.getInt(ext + 4)]
                val attributeStart = buf.getShort(ext + 8).toInt() and 0xFFFF
                val attributeSize = buf.getShort(ext + 10).toInt() and 0xFFFF
                val attributeCount = buf.getShort(ext + 12).toInt() and 0xFFFF
                val attributes = (0 until attributeCount).map { i ->
                    val a = ext + attributeStart + i * attributeSize
                    Attribute(
                        offset = a,
                        name = strings[buf.getInt(a + 4)],
                        type = buf.get(a + 15).toInt() and 0xFF,
                        data = buf.getInt(a + 16),
                    )
                }
                action(name, attributes)
            }
            chunk += size
        }
    }

    private fun writeStringPool(): ByteArray {
        val data = ByteArrayOutputStream()
        val offsets = IntArray(strings.size)
        strings.forEachIndexed { i, s ->
            offsets[i] = data.size()
            if (utf8) writeUtf8(data, s) else writeUtf16(data, s)
        }
        while (data.size() % 4 != 0) data.write(0)
        val headerSize = 28
        val stringsStart = headerSize + 4 * strings.size
        val size = stringsStart + data.size()
        val out = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        out.putShort(RES_STRING_POOL_TYPE.toShort()).putShort(headerSize.toShort()).putInt(size)
        out.putInt(strings.size).putInt(0).putInt(poolFlags and SORTED_FLAG.inv())
        out.putInt(stringsStart).putInt(0)
        offsets.forEach { out.putInt(it) }
        out.put(data.toByteArray())
        return out.array()
    }

    private companion object {
        const val RES_STRING_POOL_TYPE = 0x0001
        const val RES_XML_TYPE = 0x0003
        const val RES_XML_START_ELEMENT_TYPE = 0x0102
        const val UTF8_FLAG = 0x100
        const val SORTED_FLAG = 0x1
        const val TYPE_STRING = 0x03
        const val TYPE_INT_DEC = 0x10
        const val TYPE_INT_BOOLEAN = 0x12

        fun readUtf8(buf: ByteBuffer, start: Int): String {
            var p = start
            fun length(): Int {
                val first = buf.get(p++).toInt() and 0xFF
                return if (first and 0x80 != 0) ((first and 0x7F) shl 8) or (buf.get(p++).toInt() and 0xFF) else first
            }
            length() // length in UTF-16 units
            val byteLength = length()
            val bytes = ByteArray(byteLength) { buf.get(p + it) }
            return String(bytes, Charsets.UTF_8)
        }

        fun readUtf16(buf: ByteBuffer, start: Int): String {
            var p = start
            var length = buf.getShort(p).toInt() and 0xFFFF
            p += 2
            if (length and 0x8000 != 0) {
                length = ((length and 0x7FFF) shl 16) or (buf.getShort(p).toInt() and 0xFFFF)
                p += 2
            }
            return String(CharArray(length) { buf.getChar(p + 2 * it) })
        }

        fun writeUtf8(out: ByteArrayOutputStream, s: String) {
            val bytes = s.toByteArray(Charsets.UTF_8)
            writeUtf8Length(out, s.length)
            writeUtf8Length(out, bytes.size)
            out.write(bytes)
            out.write(0)
        }

        fun writeUtf8Length(out: ByteArrayOutputStream, length: Int) {
            require(length <= 0x7FFF) { "String too long" }
            if (length > 0x7F) {
                out.write(0x80 or (length shr 8))
                out.write(length and 0xFF)
            } else {
                out.write(length)
            }
        }

        fun writeUtf16(out: ByteArrayOutputStream, s: String) {
            require(s.length <= 0x7FFF) { "String too long" }
            out.write(s.length and 0xFF)
            out.write(s.length shr 8)
            for (c in s) {
                out.write(c.code and 0xFF)
                out.write(c.code shr 8)
            }
            out.write(0)
            out.write(0)
        }
    }
}
