// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

/** The door to native/engine.c. */
internal object Quick {
    init { loadScriptLibrary() }
    @JvmStatic external fun open(host: QuickHost, memory: Long, stack: Long): Long
    @JvmStatic external fun eval(h: Long, code: ByteArray, name: ByteArray): ByteArray?
    @JvmStatic external fun invoke(h: Long, function: ByteArray, arg: ByteArray): ByteArray?
    @JvmStatic external fun stop(h: Long)
    @JvmStatic external fun close(h: Long)
}

internal class QuickHost(private val host: ScriptHost) {
    /** Called from C: names and texts are UTF-8; the answer's first byte says what it is. */
    @Suppress("unused")
    fun call(op: ByteArray, arg: ByteArray?, bytes: ByteArray?): ByteArray? = try {
        when (val r = host.call(op.decodeToString(), arg?.decodeToString().orEmpty(), bytes)) {
            is String -> { val b = r.encodeToByteArray(); ByteArray(b.size + 1).also { it[0] = 1; b.copyInto(it, 1) } }
            is ByteArray -> ByteArray(r.size + 1).also { it[0] = 2; r.copyInto(it, 1) }
            else -> null
        }
    } catch (e: Throwable) { byteArrayOf(3) + (e.message ?: e::class.simpleName ?: "Error").encodeToByteArray() }
}

actual class ScriptEngine actual constructor(host: ScriptHost) {
    private val lock = Any()
    private var h = Quick.open(QuickHost(host), 1L shl 30, 6L shl 20).also { if (it == 0L) throw ScriptError("No memory for the engine", "") }

    private fun answer(b: ByteArray?): String? = when {
        b == null || b.isEmpty() || b[0].toInt() == 0 -> null
        b[0].toInt() == 3 -> throw scriptError(b.decodeToString(1, b.size))
        else -> b.decodeToString(1, b.size)
    }

    actual fun run(code: String, name: String) { answer(Quick.eval(h, code.encodeToByteArray(), name.encodeToByteArray())) }
    actual fun invoke(function: String, arg: String): String? = answer(Quick.invoke(h, function.encodeToByteArray(), arg.encodeToByteArray()))
    actual fun stop() { synchronized(lock) { if (h != 0L) Quick.stop(h) } }
    actual fun close() { synchronized(lock) { val x = h; h = 0L; if (x != 0L) Quick.close(x) } }
}

actual fun scriptThread(name: String, body: () -> Unit) { Thread(null, body, name, 16L shl 20).apply { isDaemon = true; start() } }
