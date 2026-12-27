// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

/** What a script asks of the app: an answer is a String, a ByteArray or nothing; an exception becomes the script's own Error. */
fun interface ScriptHost { fun call(op: String, arg: String, bytes: ByteArray?): Any? }

/** A mistake in a script: what went wrong and where. */
class ScriptError(message: String, val where: String) : Exception(message)

/**
 * JavaScript away from the app's own code: it sees one function, `__host(op, text, bytes)`, and nothing else of the device. QuickJS on
 * Android and computers, the system's own JavaScriptCore on iPhone. Everything but [stop] is called from one thread, see [scriptThread].
 */
expect class ScriptEngine(host: ScriptHost) {
    /** Runs [code] and what it leaves for later (promises that are ready). Throws [ScriptError]. */
    fun run(code: String, name: String)
    /** Calls the global function [function] with one text. */
    fun invoke(function: String, arg: String): String?
    /** From any thread: what runs now ends at once, an endless loop too. */
    fun stop()
    fun close()
}

/** A thread with a stack deep enough for scripts. */
expect fun scriptThread(name: String, body: () -> Unit)

/** The two halves of an error as the engines give it: the message, a line break, the lines of the stack. */
internal fun scriptError(s: String): ScriptError {
    // (a message may itself have several lines: the stack starts with the first "at …" or "name@file")
    val lines = s.split('\n')
    val at = lines.indexOfFirst { val t = it.trimStart(); t.startsWith("at ") || Regex("^[^\\s]*@[^\\s]*:\\d+").containsMatchIn(t) }.let { if (it < 0) lines.size else it }
    return ScriptError(lines.take(at.coerceAtLeast(1)).joinToString("\n").trim(), lines.drop(at.coerceAtLeast(1)).joinToString("\n").trim())
}

/** Where a mistake came from as Apple's engine says it ("name@file:///code.js:3:5"), said the way all the others do ("    at name (code.js:3:5)"). */
internal fun appleStack(stack: String): String = stack.lineSequence().mapNotNull { l ->
    val at = l.lastIndexOf('@'); val name = if (at > 0) l.substring(0, at).trim() else ""; val place = l.substring(at + 1).trim().removePrefix("file:///")
    when {
        place.isEmpty() || place == "[native code]" -> null
        name.isEmpty() || name == "global code" || name == "eval code" -> "    at $place"
        else -> "    at $name ($place)"
    }
}.joinToString("\n")
