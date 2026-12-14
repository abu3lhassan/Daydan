package com.abu3lhassan.daydan.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reads the cells of an old-style Excel file (.xls, BIFF8 inside an OLE2 container): just enough for
 * published tables of text and numbers. Formulas give their cached number; styles, charts and pictures are ignored.
 * Returns each sheet's name with its cells keyed by (row, column), both from 0.
 */
object XlsReader {
    class NotXls(message: String) : Exception(message)

    fun sheets(file: ByteArray): List<Pair<String, Map<Pair<Int, Int>, Any>>> {
        val workbook = oleStream(file, "Workbook") ?: oleStream(file, "Book") ?: throw NotXls("no workbook stream")
        val records = records(workbook)
        val names = ArrayList<Pair<Int, String>>()
        var sst: List<String> = emptyList()
        records.forEachIndexed { i, (type, data) ->
            when (type) {
                0x85 -> names += le(data).getInt(0) to shortString(data, 6)
                0xFC -> {
                    val parts = arrayListOf(data)
                    var k = i + 1
                    while (k < records.size && records[k].first == 0x3C) { parts += records[k].second; k++ }
                    sst = sharedStrings(parts)
                }
            }
        }
        val byOffset = HashMap<Int, HashMap<Pair<Int, Int>, Any>>()
        var current: HashMap<Pair<Int, Int>, Any>? = null
        var pos = 0
        while (pos + 4 <= workbook.size) {
            val h = le(workbook, pos)
            val type = h.getShort(0).toInt() and 0xFFFF
            val len = h.getShort(2).toInt() and 0xFFFF
            if (pos + 4 + len > workbook.size) break
            val d = le(workbook, pos + 4, len)
            fun rc() = (d.getShort(0).toInt() and 0xFFFF) to (d.getShort(2).toInt() and 0xFFFF)
            when (type) {
                0x809 -> current = HashMap<Pair<Int, Int>, Any>().also { byOffset[pos] = it }
                0xFD -> current?.put(rc(), sst.getOrElse(d.getInt(6)) { "" })
                0x203 -> current?.put(rc(), d.getDouble(6))
                0x27E -> current?.put(rc(), rk(d.getInt(6)))
                0xBD -> {
                    val (r, c) = rc()
                    for (q in 0 until (len - 6) / 6) current?.put(r to c + q, rk(d.getInt(4 + q * 6 + 2)))
                }
                0x06 -> if (len >= 14 && !(d.get(12) == 0xFF.toByte() && d.get(13) == 0xFF.toByte())) current?.put(rc(), d.getDouble(6))
            }
            pos += 4 + len
        }
        return names.map { (offset, name) -> name to (byOffset[offset] ?: emptyMap()) }
    }

    private fun le(b: ByteArray, off: Int = 0, len: Int = b.size - off): ByteBuffer = ByteBuffer.wrap(b, off, len).slice().order(ByteOrder.LITTLE_ENDIAN)

    private fun records(w: ByteArray): List<Pair<Int, ByteArray>> {
        val out = ArrayList<Pair<Int, ByteArray>>()
        var i = 0
        while (i + 4 <= w.size) {
            val h = le(w, i)
            val t = h.getShort(0).toInt() and 0xFFFF
            val l = h.getShort(2).toInt() and 0xFFFF
            if (i + 4 + l > w.size) break
            out += t to w.copyOfRange(i + 4, i + 4 + l)
            i += 4 + l
        }
        return out
    }

    private fun shortString(d: ByteArray, at: Int): String {
        val n = d[at].toInt() and 0xFF
        val wide = d[at + 1].toInt() and 1 == 1
        return if (wide) String(d, at + 2, n * 2, Charsets.UTF_16LE) else String(d, at + 2, n, Charsets.ISO_8859_1)
    }

    private fun rk(v: Int): Double {
        val n = if (v and 2 != 0) (v shr 2).toDouble()
        else java.lang.Double.longBitsToDouble((v.toLong() and 0xFFFFFFFCL) shl 32)
        return if (v and 1 != 0) n / 100.0 else n
    }

    /** The shared string table; strings may run on across CONTINUE records, each restarting with an encoding flag. */
    private fun sharedStrings(parts: List<ByteArray>): List<String> {
        var pi = 0
        var buf = parts[0]
        var pos = 8
        val total = le(buf).getInt(4)
        val out = ArrayList<String>(total.coerceIn(0, 1_000_000))
        fun next() { pi++; if (pi >= parts.size) throw NotXls("string table cut short"); buf = parts[pi]; pos = 0 }
        while (out.size < total) {
            if (pos >= buf.size) next()
            val cch = le(buf, pos).getShort(0).toInt() and 0xFFFF
            val flags = buf[pos + 2].toInt()
            pos += 3
            val rich = if (flags and 8 != 0) (le(buf, pos).getShort(0).toInt() and 0xFFFF).also { pos += 2 } else 0
            val ext = if (flags and 4 != 0) le(buf, pos).getInt(0).also { pos += 4 } else 0
            var wide = flags and 1 == 1
            val s = StringBuilder()
            var left = cch
            while (left > 0) {
                if (pos >= buf.size) { next(); wide = buf[0].toInt() and 1 == 1; pos = 1 }
                val width = if (wide) 2 else 1
                val n = minOf(left, (buf.size - pos) / width)
                s.append(String(buf, pos, n * width, if (wide) Charsets.UTF_16LE else Charsets.ISO_8859_1))
                pos += n * width; left -= n
            }
            var skip = rich * 4 + ext
            while (skip > 0) {
                if (pos >= buf.size) next()
                val k = minOf(skip, buf.size - pos); pos += k; skip -= k
            }
            out += s.toString()
        }
        return out
    }

    /** One named stream of an OLE2 compound file (regular sectors only: the streams read here are over 4 KB). */
    private fun oleStream(b: ByteArray, name: String): ByteArray? {
        if (b.size < 512 || le(b).getLong(0) != 0xE11AB1A1E011CFD0uL.toLong()) throw NotXls("not an OLE2 file")
        val h = le(b)
        val ss = 1 shl (h.getShort(0x1E).toInt() and 0xFFFF)
        fun sector(i: Int): ByteArray {
            val from = 512 + i.toLong() * ss
            if (i < 0 || from + ss > b.size) throw NotXls("sector out of range")
            return b.copyOfRange(from.toInt(), from.toInt() + ss)
        }
        val fatCount = h.getInt(0x2C)
        val difat = ArrayList<Int>()
        for (k in 0 until 109) difat += h.getInt(0x4C + k * 4)
        var dNext = h.getInt(0x44)
        var guard = 0
        while (dNext >= 0 && guard++ < 10_000) {
            val s = le(sector(dNext))
            for (k in 0 until ss / 4 - 1) difat += s.getInt(k * 4)
            dNext = s.getInt(ss - 4)
        }
        val fat = IntArray(fatCount * (ss / 4))
        for (f in 0 until fatCount) {
            val s = le(sector(difat[f]))
            for (k in 0 until ss / 4) fat[f * (ss / 4) + k] = s.getInt(k * 4)
        }
        fun chain(start: Int): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            var i = start; var steps = 0
            while (i >= 0 && steps++ <= fat.size) { out.write(sector(i)); i = fat.getOrElse(i) { -2 } }
            return out.toByteArray()
        }
        val dir = chain(h.getInt(0x30))
        for (k in 0 until dir.size / 128) {
            val e = le(dir, k * 128, 128)
            val nameLen = (e.getShort(64).toInt() and 0xFFFF)
            if (nameLen < 2) continue
            val n = String(dir, k * 128, nameLen - 2, Charsets.UTF_16LE)
            if (n == name) return chain(e.getInt(116)).copyOf(e.getInt(120))
        }
        return null
    }
}
