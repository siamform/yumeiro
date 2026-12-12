/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online

import java.io.ByteArrayOutputStream

/** r48: writes small real DEX files (string, type, method ids, class data, code) for scanner tests. */
object TestDex {
    /** One method body per class: a list of instructions, each either invoke(method) or const-string(string). */
    sealed interface Op
    data class Invoke(val owner: String, val name: String) : Op
    data class ConstString(val value: String) : Op
    object Wide : Op // const-wide (5 code units): checks instruction stepping

    fun build(classes: Map<String, List<Op>>): ByteArray {
        val strings = sortedSetOf<String>()
        classes.forEach { (c, ops) ->
            strings += c
            ops.forEach { when (it) { is Invoke -> { strings += it.owner; strings += it.name }; is ConstString -> strings += it.value; Wide -> {} } }
        }
        strings += "V"; strings += "run"
        val sList = strings.toList()
        fun si(s: String) = sList.indexOf(s)
        val typeList = (classes.keys + classes.values.flatten().filterIsInstance<Invoke>().map { it.owner } + "V").distinct().sorted()
        fun ti(t: String) = typeList.indexOf(t)
        data class M(val owner: String, val name: String)
        val methodList = (classes.values.flatten().filterIsInstance<Invoke>().map { M(it.owner, it.name) } + classes.keys.map { M(it, "run") }).distinct()
        fun mi(m: M) = methodList.indexOf(m)

        val headerSize = 0x70
        val stringIdsOff = headerSize
        val typeIdsOff = stringIdsOff + sList.size * 4
        val protoIdsOff = typeIdsOff + typeList.size * 4
        val methodIdsOff = protoIdsOff + 12
        val classDefsOff = methodIdsOff + methodList.size * 8
        val dataOff = classDefsOff + classes.size * 32

        val data = ByteArrayOutputStream()
        fun pos() = dataOff + data.size()
        fun uleb(v: Int) { var x = v; while (true) { val b = x and 0x7f; x = x ushr 7; if (x == 0) { data.write(b); return }; data.write(b or 0x80) } }
        fun le16(v: Int) { data.write(v and 0xff); data.write((v shr 8) and 0xff) }
        fun le32(v: Int) { le16(v and 0xffff); le16((v ushr 16) and 0xffff) }
        fun align4() { while (pos() % 4 != 0) data.write(0) }

        val stringOffs = sList.map { s -> val o = pos(); uleb(s.length); data.write(s.toByteArray(Charsets.UTF_8)); data.write(0); o }
        val codeOffs = classes.map { (_, ops) ->
            align4()
            val o = pos()
            val units = ArrayList<Int>()
            ops.forEach {
                when (it) {
                    is Invoke -> { units += (1 shl 12) or 0x6e; units += mi(M(it.owner, it.name)); units += 0 }
                    is ConstString -> { units += 0x1a; units += si(it.value) }
                    Wide -> { units += 0x18; repeat(4) { units += 0 } }
                }
            }
            units += 0x0e // return-void
            le16(1); le16(1); le16(1); le16(0); le32(0); le32(units.size)
            units.forEach { le16(it) }
            o
        }
        val classDataOffs = classes.keys.mapIndexed { i, c ->
            val o = pos()
            uleb(0); uleb(0); uleb(1); uleb(0)
            uleb(mi(M(c, "run"))); uleb(1); uleb(codeOffs[i])
            o
        }

        val out = ByteArray(dataOff + data.size())
        fun put32(at: Int, v: Int) { out[at] = v.toByte(); out[at + 1] = (v shr 8).toByte(); out[at + 2] = (v shr 16).toByte(); out[at + 3] = (v shr 24).toByte() }
        fun put16(at: Int, v: Int) { out[at] = v.toByte(); out[at + 1] = (v shr 8).toByte() }
        "dex\n035\u0000".toByteArray(Charsets.ISO_8859_1).copyInto(out)
        put32(0x38, sList.size); put32(0x3C, stringIdsOff)
        put32(0x40, typeList.size); put32(0x44, typeIdsOff)
        put32(0x48, 1); put32(0x4C, protoIdsOff)
        put32(0x58, methodList.size); put32(0x5C, methodIdsOff)
        put32(0x60, classes.size); put32(0x64, classDefsOff)
        stringOffs.forEachIndexed { i, o -> put32(stringIdsOff + i * 4, o) }
        typeList.forEachIndexed { i, t -> put32(typeIdsOff + i * 4, si(t)) }
        put32(protoIdsOff, si("V")); put32(protoIdsOff + 4, ti("V")); put32(protoIdsOff + 8, 0)
        methodList.forEachIndexed { i, m -> put16(methodIdsOff + i * 8, ti(m.owner)); put16(methodIdsOff + i * 8 + 2, 0); put32(methodIdsOff + i * 8 + 4, si(m.name)) }
        classes.keys.forEachIndexed { i, c ->
            val b = classDefsOff + i * 32
            put32(b, ti(c)); put32(b + 24, classDataOffs[i])
        }
        data.toByteArray().copyInto(out, dataOff)
        return out
    }

}
