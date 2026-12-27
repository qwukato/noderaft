// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.figma

/*
 * Kiwi, the encoding of Figma's files and of its clipboard: records whose fields are numbered, with the list of all kinds of
 * record (the schema) written beside them. Everything is read by the file's own schema, so a newer Figma's file is read as well:
 * what this app doesn't know is passed over.
 */

internal class KiwiField(val name: String, val type: Int, val array: Boolean, val id: Int)

internal class KiwiDef(val name: String, val kind: Int, val fields: Array<KiwiField>) {
    /** Places of the fields by number (messages) and by name. */
    val byId: Array<KiwiField?> = arrayOfNulls<KiwiField>(if (kind == MESSAGE) (fields.maxOfOrNull { it.id } ?: 0) + 1 else 0).also { a -> if (kind == MESSAGE) fields.forEach { a[it.id] = it } }
    val byName: Map<String, KiwiField> = fields.associateBy { it.name }
    companion object { const val ENUM = 0; const val STRUCT = 1; const val MESSAGE = 2 }
}

/** What a record says, by name. */
abstract class Fields {
    abstract operator fun get(name: String): Any?
    operator fun contains(name: String) = get(name) != null

    fun rec(name: String): Fields? = get(name) as? Fields
    fun str(name: String): String? = get(name) as? String
    /** (Not a number is Figma's way to say "not set") */
    fun num(name: String): Float? = when (val v = get(name)) { is Float -> v.takeIf { it.isFinite() }; is Int -> v.toFloat(); is Double -> v.toFloat().takeIf { it.isFinite() }; is Long -> v.toFloat(); else -> null }
    fun int(name: String): Int? = when (val v = get(name)) { is Int -> v; is Float -> v.toInt(); is Long -> v.toInt(); is Double -> v.toInt(); else -> null }
    fun flag(name: String): Boolean? = get(name) as? Boolean
    fun bytes(name: String): ByteArray? = get(name) as? ByteArray
    @Suppress("UNCHECKED_CAST")
    fun list(name: String): List<Fields> = (get(name) as? List<Any?>)?.let { l -> if (l.all { it is Fields }) l as List<Fields> else emptyList() } ?: emptyList()
    fun values(name: String): List<Any?> = get(name) as? List<*> ?: emptyList<Any?>()
}

/** A record read by a schema: its own fields only, side by side. */
internal class KiwiRecord(val def: KiwiDef, private val names: Array<String?>, private val vals: Array<Any?>, private val n: Int) : Fields() {
    override fun get(name: String): Any? { for (i in 0 until n) if (names[i] == name) return vals[i]; return null }
    fun each(f: (String, Any?) -> Unit) { for (i in 0 until n) f(names[i]!!, vals[i]) }
}

/** [base] with some fields said anew: what an instance changes in a layer of its component. */
internal class Over(val base: Fields, private val top: List<Fields>) : Fields() {
    override fun get(name: String): Any? { for (t in top) t[name]?.let { return it }; return base[name] }
}

/** A record put together here. */
class Made(val map: Map<String, Any?>) : Fields() { override fun get(name: String): Any? = map[name] }

internal class Kiwi(private val defs: Array<KiwiDef>) {
    private val byName = defs.associateBy { it.name }
    fun def(name: String): KiwiDef = byName[name] ?: throw PackError("no $name in the schema")

    // ---- reading

    private class Src(val b: ByteArray, var p: Int = 0) {
        fun byte(): Int { if (p >= b.size) throw PackError("cut short"); return b[p++].toInt() and 0xFF }
        fun uint(): Int { var v = 0; var s = 0; while (true) { val x = byte(); v = v or ((x and 127) shl s); s += 7; if (x < 128 || s >= 35) return v } }
        fun int(): Int { val v = uint(); return if (v and 1 != 0) (v ushr 1).inv() else v ushr 1 }
        fun long(): Long { var v = 0L; var s = 0; while (true) { val x = byte(); if (s == 56) return v or (x.toLong() shl 56); v = v or ((x and 127).toLong() shl s); s += 7; if (x < 128) return v } }
        fun float(): Float {
            val f = byte(); if (f == 0) return 0f
            val bits = f or (byte() shl 8) or (byte() shl 16) or (byte() shl 24)
            return Float.fromBits((bits shl 23) or (bits ushr 9))
        }
        fun str(): String { val s = p; while (p < b.size && b[p] != 0.toByte()) p++; if (p >= b.size) throw PackError("cut short"); return b.decodeToString(s, p++) }
    }

    /** Reads a [root] record from [b]; the fields named in [skip] are passed over without being kept. */
    fun read(b: ByteArray, root: String, skip: Set<String> = emptySet()): Fields {
        val src = Src(b)
        // (one pair of growing lists for each depth: no garbage for thousands of layers)
        fun value(type: Int, keep: Boolean): Any? = when (type) {
            -1 -> src.byte() != 0
            -2 -> src.byte()
            -3 -> src.int()
            -4 -> src.uint()
            -5 -> src.float()
            -6 -> if (keep) src.str() else { while (src.byte() != 0) Unit; null }
            -7 -> src.long().let { v -> if (v and 1L != 0L) (v ushr 1).inv() else v ushr 1 }
            -8 -> src.long()
            else -> record(src, defs[type], keep, skip, ::value)
        }
        return value(defs.indexOf(def(root)), true) as Fields
    }

    private fun many(src: Src, f: KiwiField, keep: Boolean, value: (Int, Boolean) -> Any?): Any? {
        val n = src.uint()
        if (n < 0) throw PackError("bad list")
        if (f.type == -2) { if (src.p + n > src.b.size) throw PackError("cut short"); val from = src.p; src.p += n; return if (keep) src.b.copyOfRange(from, from + n) else null }
        if (!keep) { repeat(n) { value(f.type, false) }; return null }
        val out = ArrayList<Any?>(minOf(n, 4096)); repeat(n) { out += value(f.type, true) }; return out
    }

    private fun record(src: Src, d: KiwiDef, keep: Boolean, skip: Set<String>, value: (Int, Boolean) -> Any?): Any? = when (d.kind) {
        KiwiDef.ENUM -> { val v = src.uint(); if (keep) d.fields.firstOrNull { it.id == v }?.name else null }
        KiwiDef.STRUCT -> {
            val names = arrayOfNulls<String>(d.fields.size); val vals = arrayOfNulls<Any?>(d.fields.size)
            d.fields.forEachIndexed { i, f -> names[i] = f.name; vals[i] = if (f.array) many(src, f, keep, value) else value(f.type, keep) }
            if (keep) KiwiRecord(d, names, vals, d.fields.size) else null
        }
        else -> {
            var names = arrayOfNulls<String>(if (keep) 8 else 0); var vals = arrayOfNulls<Any?>(names.size); var n = 0
            while (true) {
                val id = src.uint()
                if (id == 0) break
                val f = d.byId.getOrNull(id) ?: throw PackError("${d.name} has no field $id")
                val k = keep && f.name !in skip
                val v = if (f.array) many(src, f, k, value) else value(f.type, k)
                if (!k || v == null) continue
                if (n == names.size) { names = names.copyOf(n * 2); vals = vals.copyOf(n * 2) }
                names[n] = f.name; vals[n++] = v
            }
            if (keep) KiwiRecord(d, names.copyOf(n), vals.copyOf(n), n) else null
        }
    }

    // ---- writing

    private fun Out.uint(v: Int) { var x = v; while (x and 127.inv() != 0) { byte((x and 127) or 128); x = x ushr 7 }; byte(x) }
    private fun Out.str(s: String) { bytes(s.replace("\u0000", "").encodeToByteArray()); byte(0) }
    private fun Out.float(v: Float) {
        val b = v.toRawBits(); val r = (b ushr 23) or (b shl 9)
        if (r and 255 == 0) byte(0) else u32(r)
    }

    /** Writes [v] as a [root] record. Records are maps (names the schema doesn't have are left out), enums their names. */
    fun write(v: Map<String, Any?>, root: String): ByteArray {
        val out = Out(1 shl 16)
        put(out, defs.indexOf(def(root)), v)
        return out.done()
    }

    /** One [kind] record after those already in [out]. */
    fun add(out: Out, kind: String, v: Map<String, Any?>) = put(out, numbers.getOrPut(kind) { defs.indexOf(def(kind)) }, v)
    private val numbers = HashMap<String, Int>()

    /** The head of a list named [field] in a [kind] record that goes on with [n] things of its own. */
    fun list(out: Out, kind: String, field: String, n: Int) { out.uint(def(kind).fields.first { it.name == field }.id); out.uint(n) }

    private fun put(out: Out, type: Int, v: Any?) {
        when (type) {
            -1 -> out.byte(if (v == true) 1 else 0)
            -2 -> out.byte((v as Number).toInt())
            -3 -> (v as Number).toInt().let { out.uint((it shl 1) xor (it shr 31)) }
            -4 -> out.uint((v as Number).toInt())
            -5 -> out.float((v as? Number)?.toFloat() ?: 0f)
            -6 -> out.str(v as? String ?: "")
            -7, -8 -> { var x = (v as Number).toLong(); if (type == -7) x = (x shl 1) xor (x shr 63); var i = 0; while (x and 127L.inv() != 0L && i < 8) { out.byte(((x and 127) or 128).toInt()); x = x ushr 7; i++ }; out.byte(x.toInt()) }
            else -> {
                val d = defs[type]
                if (d.kind == KiwiDef.ENUM) { out.uint(if (v is Number) v.toInt() else d.byName[v as String]?.id ?: throw PackError("${d.name} has no $v")); return }
                @Suppress("UNCHECKED_CAST") val m = v as Map<String, Any?>
                for (f in d.fields) {
                    val x = m[f.name]
                    if (d.kind == KiwiDef.MESSAGE) { if (x == null) continue; out.uint(f.id) }
                    if (!f.array) put(out, f.type, x)
                    else if (f.type == -2) { val b = x as? ByteArray ?: ByteArray(0); out.uint(b.size); out.bytes(b) }
                    else { val l = x as? List<*> ?: emptyList<Any?>(); out.uint(l.size); l.forEach { put(out, f.type, it) } }
                }
                if (d.kind == KiwiDef.MESSAGE) out.byte(0)
            }
        }
    }

    companion object {
        /** The schema as it stands in a file. */
        fun schema(b: ByteArray): Kiwi {
            val src = Src(b)
            return Kiwi(Array(src.uint()) {
                val name = src.str(); val kind = src.byte()
                KiwiDef(name, kind, Array(src.uint()) { val n = src.str(); val t = src.int(); val a = src.byte() and 1 != 0; KiwiField(n, t, a, src.uint()) })
            })
        }
    }
}
