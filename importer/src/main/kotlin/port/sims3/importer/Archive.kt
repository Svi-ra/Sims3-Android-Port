package port.sims3.importer

/** The resource archive of the original: head.bfc and 0.bfc, 1.bfc ... Entries are found by a hash of the name. */
class Archive(private val file: (String) -> ByteArray) {
    private class Entry(val part: Int, val offset: Int, val size: Int)
    private val entries = HashMap<Int, Entry>()
    private val parts = HashMap<Int, ByteArray>()

    init {
        val d = Reader(file("head.bfc"))
        repeat(d.u16()) {
            val hash = d.u16()
            d.u8()
            val offset = d.u24(); val part = d.u8(); val size = d.u24()
            check(entries.put(hash, Entry(part, offset, size)) == null) { "two entries with hash $hash" }
        }
        d.end()
    }
    fun has(name: String) = hash(name) in entries
    fun read(name: String): ByteArray {
        val e = requireNotNull(entries[hash(name)]) { "no $name in the archive" }
        return parts.getOrPut(e.part) { file("${e.part}.bfc") }.copyOfRange(e.offset, e.offset + e.size)
    }
    /** CRC-16/CCITT of the UTF-16BE name. */
    private fun hash(name: String): Int {
        var crc = 0xFFFF
        for (b in name.toByteArray(Charsets.UTF_16BE)) {
            crc = crc xor ((b.toInt() and 255) shl 8)
            repeat(8) { crc = (if (crc and 0x8000 != 0) crc shl 1 xor 0x1021 else crc shl 1) and 0xFFFF }
        }
        return crc
    }
}

/** Big-endian reader that must be read to the end. */
class Reader(private val b: ByteArray) {
    private var at = 0
    val more get() = at < b.size
    fun u8() = b[at++].toInt() and 255
    fun i8() = b[at++].toInt()
    fun u16() = u8() shl 8 or u8()
    fun i16() = u16().toShort().toInt()
    fun u24() = u8() shl 16 or u16()
    fun i32() = u16() shl 16 or u16()
    fun end() = check(!more) { "${b.size - at} bytes left" }
}
