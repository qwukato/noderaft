// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.maket.plugins

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.cstr
import kotlinx.cinterop.free
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toLong
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.Foundation.NSThread
import platform.JavaScriptCore.JSContextGetGlobalContext
import platform.JavaScriptCore.JSContextGetGlobalObject
import platform.JavaScriptCore.JSContextGetGroup
import platform.JavaScriptCore.JSContextGroupRef
import platform.JavaScriptCore.JSContextRef
import platform.JavaScriptCore.JSEvaluateScript
import platform.JavaScriptCore.JSGlobalContextCreate
import platform.JavaScriptCore.JSGlobalContextRelease
import platform.JavaScriptCore.JSObjectCallAsFunction
import platform.JavaScriptCore.JSObjectGetProperty
import platform.JavaScriptCore.JSObjectGetTypedArrayByteLength
import platform.JavaScriptCore.JSObjectGetTypedArrayByteOffset
import platform.JavaScriptCore.JSObjectGetTypedArrayBytesPtr
import platform.JavaScriptCore.JSObjectMakeError
import platform.JavaScriptCore.JSObjectMakeFunctionWithCallback
import platform.JavaScriptCore.JSObjectMakeTypedArrayWithBytesNoCopy
import platform.JavaScriptCore.JSObjectRef
import platform.JavaScriptCore.JSObjectSetProperty
import platform.JavaScriptCore.JSStringCreateWithUTF8CString
import platform.JavaScriptCore.JSStringGetMaximumUTF8CStringSize
import platform.JavaScriptCore.JSStringGetUTF8CString
import platform.JavaScriptCore.JSStringRef
import platform.JavaScriptCore.JSStringRelease
import platform.JavaScriptCore.JSValueGetTypedArrayType
import platform.JavaScriptCore.JSValueIsObject
import platform.JavaScriptCore.JSValueIsString
import platform.JavaScriptCore.JSValueMakeString
import platform.JavaScriptCore.JSValueMakeUndefined
import platform.JavaScriptCore.JSValueRef
import platform.JavaScriptCore.JSValueRefVar
import platform.JavaScriptCore.JSValueToStringCopy
import platform.JavaScriptCore.JSTypedArrayType
import platform.posix.RTLD_DEFAULT
import platform.posix.dlsym
import platform.posix.memcpy
import platform.posix.size_tVar
import kotlin.concurrent.AtomicInt
import kotlinx.cinterop.invoke

/** The engines that run now, by the address of their context: C calls back with nothing else in its hands. */
private object Running {
    private val all = HashMap<Long, ScriptEngine>()
    private val lock = platform.Foundation.NSLock()
    fun put(at: Long, e: ScriptEngine?) { lock.lock(); if (e == null) all.remove(at) else all[at] = e; lock.unlock() }
    fun of(at: Long): ScriptEngine? { lock.lock(); val e = all[at]; lock.unlock(); return e }
}

private fun jsString(s: String): JSStringRef? = JSStringCreateWithUTF8CString(s.replace("\u0000", "\uFFFD"))

private fun textOf(ctx: JSContextRef?, v: JSValueRef?): String = memScoped {
    val s = JSValueToStringCopy(ctx, v, null) ?: return ""
    val n = JSStringGetMaximumUTF8CStringSize(s)
    val b = nativeHeap.allocArray<ByteVar>(n.toLong())
    val got = JSStringGetUTF8CString(s, b, n).toInt()
    JSStringRelease(s)
    val out = if (got > 1) b.readBytes(got - 1).decodeToString() else ""
    nativeHeap.free(b)
    out
}

private fun hostCall(ctx: JSContextRef?, @Suppress("UNUSED_PARAMETER") f: JSObjectRef?, @Suppress("UNUSED_PARAMETER") self: JSObjectRef?, count: platform.posix.size_t, args: CPointer<JSValueRefVar>?, exception: CPointer<JSValueRefVar>?): JSValueRef? {
    val e = Running.of(JSContextGetGlobalContext(ctx).toLong()) ?: return JSValueMakeUndefined(ctx)
    val n = count.toInt()
    val op = textOf(ctx, args!![0])
    val arg = if (n > 1 && JSValueIsString(ctx, args[1])) textOf(ctx, args[1]) else ""
    val bytes = if (n > 2 && JSValueIsObject(ctx, args[2]) && JSValueGetTypedArrayType(ctx, args[2], null) != JSTypedArrayType.kJSTypedArrayTypeNone) {
        val o = args[2]
        val len = JSObjectGetTypedArrayByteLength(ctx, o, null).toInt()
        if (len == 0) ByteArray(0) else {
            val base = JSObjectGetTypedArrayBytesPtr(ctx, o, null)
            val off = JSObjectGetTypedArrayByteOffset(ctx, o, null).toInt()
            base!!.reinterpret<ByteVar>().readBytes(off + len).let { if (off == 0) it else it.copyOfRange(off, off + len) }
        }
    } else null
    return try {
        // (stopped: whatever it asks for now is refused)
        if (e.stopped.value != 0) throw Exception("interrupted")
        when (val r = e.host.call(op, arg, bytes)) {
            is String -> { val s = jsString(r); JSValueMakeString(ctx, s).also { JSStringRelease(s) } }
            is ByteArray -> {
                val p = platform.posix.malloc(maxOf(1, r.size).toULong())
                if (r.isNotEmpty()) r.usePinned { memcpy(p, it.addressOf(0), r.size.toULong()) }
                JSObjectMakeTypedArrayWithBytesNoCopy(ctx, JSTypedArrayType.kJSTypedArrayTypeUint8Array, p, r.size.toULong(), staticCFunction { b, _ -> platform.posix.free(b) }, null, exception)
            }
            else -> JSValueMakeUndefined(ctx)
        }
    } catch (x: Throwable) {
        memScoped {
            val s = jsString(x.message ?: x::class.simpleName ?: "Error")
            val a = alloc<JSValueRefVar>(); a.value = JSValueMakeString(ctx, s)
            JSStringRelease(s)
            exception?.pointed?.value = JSObjectMakeError(ctx, 1u, a.ptr, null)
        }
        JSValueMakeUndefined(ctx)
    }
}

/** A promise that failed with nobody to hear of it: (the promise, the reason). */
private fun lostPromise(ctx: JSContextRef?, @Suppress("UNUSED_PARAMETER") f: JSObjectRef?, @Suppress("UNUSED_PARAMETER") self: JSObjectRef?, count: platform.posix.size_t, args: CPointer<JSValueRefVar>?, @Suppress("UNUSED_PARAMETER") exception: CPointer<JSValueRefVar>?): JSValueRef? {
    val e = Running.of(JSContextGetGlobalContext(ctx).toLong())
    if (e != null && count.toInt() > 1) try { e.host.call("rejected", e.mistake(args!![1]), null) } catch (_: Throwable) {}
    return JSValueMakeUndefined(ctx)
}

/** How many times the engine has asked whether to go on (for tests). */
internal val askedToGoOn = AtomicInt(0)

private fun shouldStop(ctx: JSContextRef?, @Suppress("UNUSED_PARAMETER") more: COpaquePointer?): Boolean {
    askedToGoOn.incrementAndGet()
    val e = Running.of(JSContextGetGlobalContext(ctx).toLong())
    if (e == null || e.stopped.value != 0) return true
    // (asked once, it asks no more unless it is told to again)
    timeLimit(ctx); return false
}

private typealias ShouldStop = CFunction<(JSContextRef?, COpaquePointer?) -> Boolean>

/** The engine asks after a quarter of a second of work whether to go on. Apple keeps this function to itself, so it is looked up by name; without it everything else works. */
private fun timeLimit(ctx: JSContextRef?) {
    dlsym(RTLD_DEFAULT, "JSContextGroupSetExecutionTimeLimit")?.reinterpret<CFunction<(JSContextGroupRef?, Double, CPointer<ShouldStop>?, COpaquePointer?) -> Unit>>()
        ?.invoke(JSContextGetGroup(ctx), 0.25, staticCFunction(::shouldStop), null)
}

/** Before the first engine: loops look for the question themselves, they aren't waited for to be interrupted from outside (which a debugger or another handler of signals may keep from happening). */
private val loopsLook: Int by lazy { platform.posix.setenv("JSC_usePollingTraps", "1", 1) }

actual class ScriptEngine actual constructor(internal val host: ScriptHost) {
    private val ctx = run { loopsLook; JSGlobalContextCreate(null) } ?: throw ScriptError("No memory for the engine", "")
    private val at = ctx.toLong()
    internal val stopped = AtomicInt(0)
    private var closed = false

    init {
        Running.put(at, this)
        val name = jsString("__host")
        val f = JSObjectMakeFunctionWithCallback(ctx, name, staticCFunction(::hostCall))
        JSObjectSetProperty(ctx, JSContextGetGlobalObject(ctx), name, f, 0u, null)
        JSStringRelease(name)
        timeLimit(ctx)
        val lost = jsString("__rejected")
        val g = JSObjectMakeFunctionWithCallback(ctx, lost, staticCFunction(::lostPromise))
        dlsym(RTLD_DEFAULT, "JSGlobalContextSetUnhandledRejectionCallback")?.reinterpret<CFunction<(platform.JavaScriptCore.JSGlobalContextRef?, JSObjectRef?, CPointer<JSValueRefVar>?) -> Unit>>()?.invoke(ctx, g, null)
        JSStringRelease(lost)
    }

    internal fun mistake(v: JSValueRef?): String {
        val say = textOf(ctx, v)
        if (!JSValueIsObject(ctx, v)) return say
        fun part(k: String): String { val s = jsString(k); val p = JSObjectGetProperty(ctx, v, s, null); JSStringRelease(s); return if (p != null && !platform.JavaScriptCore.JSValueIsUndefined(ctx, p)) textOf(ctx, p) else "" }
        val stack = appleStack(part("stack")).ifBlank { part("line").takeIf { it.isNotBlank() }?.let { "    at ${part("sourceURL").removePrefix("file:///")}:$it" }.orEmpty() }
        return "$say\n$stack"
    }

    private fun check(x: JSValueRef?) { if (x != null) throw if (stopped.value != 0) ScriptError("interrupted", "") else scriptError(mistake(x)) }

    actual fun run(code: String, name: String) = memScoped {
        val c = jsString(code); val n = jsString(name)
        val x = alloc<JSValueRefVar>()
        platform.JavaScriptCore.JSStringCreateWithUTF8CString("file:///$name").let { u ->
            val url = platform.JavaScriptCore.JSStringRetain(u)
            JSEvaluateScript(ctx, c, null, url, 1, x.ptr)
            JSStringRelease(url); JSStringRelease(u)
        }
        JSStringRelease(c); JSStringRelease(n)
        check(x.value)
    }

    actual fun invoke(function: String, arg: String): String? = memScoped {
        val x = alloc<JSValueRefVar>()
        val n = jsString(function); val f = JSObjectGetProperty(ctx, JSContextGetGlobalObject(ctx), n, x.ptr); JSStringRelease(n)
        val s = jsString(arg)
        val a = alloc<JSValueRefVar>(); a.value = JSValueMakeString(ctx, s); JSStringRelease(s)
        val r = JSObjectCallAsFunction(ctx, f, null, 1u, a.ptr, x.ptr)
        check(x.value)
        if (r != null && JSValueIsString(ctx, r)) textOf(ctx, r) else null
    }

    actual fun stop() { stopped.value = 1 }
    actual fun close() { if (closed) return; closed = true; stopped.value = 1; JSGlobalContextRelease(ctx); Running.put(at, null) }
}

actual fun scriptThread(name: String, body: () -> Unit) {
    NSThread { body() }.apply { this.name = name; stackSize = (16 shl 20).toULong(); start() }
}
