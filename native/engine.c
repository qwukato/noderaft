// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
//
// Between the app and QuickJS (quickjs/, MIT), which runs plugins on Android, Windows and Linux. JavaScript knows one function,
// __host(op, text, bytes); the app knows open, eval, call, stop and close. All text goes as UTF-8 bytes.
// An answer's first byte says what it is: 0 nothing, 1 text, 2 bytes, 3 a mistake (its message, a line break, where it was).

#include <jni.h>
#include <stdatomic.h>
#include <stdlib.h>
#include <string.h>
#include "quickjs/quickjs.h"

#define MOST_REJECTIONS 64

typedef struct {
    JSRuntime *rt;
    JSContext *ctx;
    JNIEnv *env;
    jobject host;
    jmethodID call;
    atomic_int stop;
    int rejected;
    JSValue promise[MOST_REJECTIONS], reason[MOST_REJECTIONS];
} Engine;

static jbyteArray answer(JNIEnv *env, char kind, const char *data, size_t len) {
    jbyteArray a = (*env)->NewByteArray(env, (jsize)len + 1);
    if (!a) return NULL;
    (*env)->SetByteArrayRegion(env, a, 0, 1, (const jbyte *)&kind);
    if (len) (*env)->SetByteArrayRegion(env, a, 1, (jsize)len, (const jbyte *)data);
    return a;
}

static jbyteArray bytes_of(JNIEnv *env, const void *data, size_t len) {
    jbyteArray a = (*env)->NewByteArray(env, (jsize)len);
    if (a && len) (*env)->SetByteArrayRegion(env, a, 0, (jsize)len, (const jbyte *)data);
    return a;
}

/** A mistake as text: its message, a line break, where it was. Frees nothing. */
static jbyteArray mistake(JNIEnv *env, JSContext *ctx, JSValueConst v, int marked) {
    size_t n = 0, m = 0;
    const char *say = JS_ToCStringLen(ctx, &n, v);
    if (!say) JS_FreeValue(ctx, JS_GetException(ctx));
    JSValue st = JS_IsObject(v) ? JS_GetPropertyStr(ctx, v, "stack") : JS_UNDEFINED;
    const char *where = JS_IsString(st) ? JS_ToCStringLen(ctx, &m, st) : NULL;
    size_t len = (say ? n : 5) + 1 + m;
    char *all = malloc(len + 1);
    memcpy(all, say ? say : "Error", say ? n : 5);
    all[say ? n : 5] = '\n';
    if (m) memcpy(all + (say ? n : 5) + 1, where, m);
    jbyteArray out = marked ? answer(env, 3, all, len) : bytes_of(env, all, len);
    free(all);
    if (say) JS_FreeCString(ctx, say);
    if (where) JS_FreeCString(ctx, where);
    JS_FreeValue(ctx, st);
    return out;
}

static JSValue host(JSContext *ctx, JSValueConst self, int argc, JSValueConst *argv) {
    Engine *e = JS_GetContextOpaque(ctx);
    JNIEnv *env = e->env;
    size_t n = 0;
    const char *op = JS_ToCStringLen(ctx, &n, argv[0]);
    if (!op) return JS_EXCEPTION;
    jbyteArray jop = bytes_of(env, op, n);
    JS_FreeCString(ctx, op);
    jbyteArray jarg = NULL, jbin = NULL;
    if (argc > 1 && !JS_IsUndefined(argv[1]) && !JS_IsNull(argv[1])) {
        const char *s = JS_ToCStringLen(ctx, &n, argv[1]);
        if (!s) { (*env)->DeleteLocalRef(env, jop); return JS_EXCEPTION; }
        jarg = bytes_of(env, s, n);
        JS_FreeCString(ctx, s);
    }
    if (argc > 2 && JS_IsObject(argv[2])) {
        size_t len = 0;
        uint8_t *p = JS_IsArrayBuffer(argv[2]) ? JS_GetArrayBuffer(ctx, &len, argv[2]) : JS_GetUint8Array(ctx, &len, argv[2]);
        if (p) jbin = bytes_of(env, p, len);
        else JS_FreeValue(ctx, JS_GetException(ctx));
    }
    jbyteArray r = (jbyteArray)(*env)->CallObjectMethod(env, e->host, e->call, jop, jarg, jbin);
    if ((*env)->ExceptionCheck(env)) { (*env)->ExceptionClear(env); r = NULL; }
    (*env)->DeleteLocalRef(env, jop);
    if (jarg) (*env)->DeleteLocalRef(env, jarg);
    if (jbin) (*env)->DeleteLocalRef(env, jbin);
    if (!r) return JS_UNDEFINED;
    jsize len = (*env)->GetArrayLength(env, r);
    JSValue out = JS_UNDEFINED;
    if (len > 0) {
        jbyte *p = (*env)->GetByteArrayElements(env, r, NULL);
        if (p[0] == 1) out = JS_NewStringLen(ctx, (const char *)p + 1, len - 1);
        else if (p[0] == 2) out = JS_NewUint8ArrayCopy(ctx, (const uint8_t *)p + 1, len - 1);
        else if (p[0] == 3) out = JS_ThrowPlainError(ctx, "%.*s", (int)(len - 1 > 2000 ? 2000 : len - 1), (const char *)p + 1);
        (*env)->ReleaseByteArrayElements(env, r, p, JNI_ABORT);
    }
    (*env)->DeleteLocalRef(env, r);
    return out;
}

static int interrupted(JSContext *ctx, void *opaque) { return atomic_load_explicit(&((Engine *)opaque)->stop, memory_order_relaxed); }

static void rejection(JSContext *ctx, JSValueConst promise, JSValueConst reason, bool handled, void *opaque) {
    Engine *e = opaque;
    if (!handled) {
        if (e->rejected < MOST_REJECTIONS) { e->promise[e->rejected] = JS_DupValue(ctx, promise); e->reason[e->rejected++] = JS_DupValue(ctx, reason); }
        return;
    }
    for (int i = 0; i < e->rejected; i++) if (JS_VALUE_GET_PTR(e->promise[i]) == JS_VALUE_GET_PTR(promise)) {
        JS_FreeValue(ctx, e->promise[i]); JS_FreeValue(ctx, e->reason[i]);
        e->rejected--;
        e->promise[i] = e->promise[e->rejected]; e->reason[i] = e->reason[e->rejected];
        return;
    }
}

/** Everything that waits its turn (promises), then what went wrong with nobody looking. Returns a mistake that ended it all, or NULL. */
static jbyteArray jobs(Engine *e, JNIEnv *env) {
    JSContext *c;
    jbyteArray bad = NULL;
    for (;;) {
        int r = JS_ExecutePendingJob(e->rt, &c);
        if (r == 0) break;
        if (r < 0) {
            JSValue x = JS_GetException(e->ctx);
            if (bad) (*env)->DeleteLocalRef(env, bad);
            bad = mistake(env, e->ctx, x, 1);
            JS_FreeValue(e->ctx, x);
            if (atomic_load(&e->stop)) break;
        }
    }
    while (e->rejected > 0 && !atomic_load(&e->stop)) {
        e->rejected--;
        JSValue p = e->promise[e->rejected], x = e->reason[e->rejected];
        jbyteArray op = bytes_of(env, "rejected", 8), say = mistake(env, e->ctx, x, 0);
        jobject r = (*env)->CallObjectMethod(env, e->host, e->call, op, say, NULL);
        if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
        if (r) (*env)->DeleteLocalRef(env, r);
        (*env)->DeleteLocalRef(env, op); (*env)->DeleteLocalRef(env, say);
        JS_FreeValue(e->ctx, p); JS_FreeValue(e->ctx, x);
    }
    return bad;
}

JNIEXPORT jlong JNICALL Java_app_maket_plugins_Quick_open(JNIEnv *env, jclass cls, jobject h, jlong memory, jlong stack) {
    Engine *e = calloc(1, sizeof(Engine));
    if (!e) return 0;
    e->env = env;
    e->rt = JS_NewRuntime();
    if (!e->rt) { free(e); return 0; }
    JS_SetMemoryLimit(e->rt, (size_t)memory);
    JS_SetMaxStackSize(e->rt, (size_t)stack);
    e->ctx = JS_NewContext(e->rt);
    if (!e->ctx) { JS_FreeRuntime(e->rt); free(e); return 0; }
    JS_SetContextOpaque(e->ctx, e);
    JS_SetInterruptHandler(e->rt, interrupted, e);
    JS_SetHostPromiseRejectionTracker(e->rt, rejection, e);
    e->host = (*env)->NewGlobalRef(env, h);
    jclass c = (*env)->GetObjectClass(env, h);
    e->call = (*env)->GetMethodID(env, c, "call", "([B[B[B)[B");
    JSValue g = JS_GetGlobalObject(e->ctx);
    JS_SetPropertyStr(e->ctx, g, "__host", JS_NewCFunction(e->ctx, host, "__host", 3));
    JS_FreeValue(e->ctx, g);
    return (jlong)(intptr_t)e;
}

static char *text(JNIEnv *env, jbyteArray a, size_t *len) {
    jsize n = (*env)->GetArrayLength(env, a);
    char *s = malloc((size_t)n + 1);
    if (!s) return NULL;
    (*env)->GetByteArrayRegion(env, a, 0, n, (jbyte *)s);
    s[n] = 0;
    *len = (size_t)n;
    return s;
}

static jbyteArray finish(Engine *e, JNIEnv *env, JSValue v) {
    jbyteArray out;
    if (JS_IsException(v)) {
        JSValue x = JS_GetException(e->ctx);
        out = mistake(env, e->ctx, x, 1);
        JS_FreeValue(e->ctx, x);
    } else if (JS_IsString(v)) {
        size_t n = 0;
        const char *s = JS_ToCStringLen(e->ctx, &n, v);
        out = answer(env, 1, s ? s : "", s ? n : 0);
        if (s) JS_FreeCString(e->ctx, s);
    } else out = answer(env, 0, NULL, 0);
    JS_FreeValue(e->ctx, v);
    jbyteArray bad = jobs(e, env);
    return bad ? bad : out;
}

JNIEXPORT jbyteArray JNICALL Java_app_maket_plugins_Quick_eval(JNIEnv *env, jclass cls, jlong h, jbyteArray code, jbyteArray name) {
    Engine *e = (Engine *)(intptr_t)h;
    e->env = env;
    JS_UpdateStackTop(e->rt);
    size_t n, m;
    char *c = text(env, code, &n), *f = text(env, name, &m);
    JSValue v = c && f ? JS_Eval(e->ctx, c, n, f, JS_EVAL_TYPE_GLOBAL) : JS_ThrowOutOfMemory(e->ctx);
    free(c); free(f);
    return finish(e, env, v);
}

JNIEXPORT jbyteArray JNICALL Java_app_maket_plugins_Quick_invoke(JNIEnv *env, jclass cls, jlong h, jbyteArray name, jbyteArray arg) {
    Engine *e = (Engine *)(intptr_t)h;
    e->env = env;
    JS_UpdateStackTop(e->rt);
    size_t n, m;
    char *f = text(env, name, &m), *a = text(env, arg, &n);
    JSValue g = JS_GetGlobalObject(e->ctx), fn = JS_GetPropertyStr(e->ctx, g, f), v = JS_NewStringLen(e->ctx, a, n);
    JSValue r = JS_Call(e->ctx, fn, g, 1, &v);
    JS_FreeValue(e->ctx, v); JS_FreeValue(e->ctx, fn); JS_FreeValue(e->ctx, g);
    free(f); free(a);
    return finish(e, env, r);
}

/** From any thread: what runs now ends at once. */
JNIEXPORT void JNICALL Java_app_maket_plugins_Quick_stop(JNIEnv *env, jclass cls, jlong h) { atomic_store(&((Engine *)(intptr_t)h)->stop, 1); }

JNIEXPORT void JNICALL Java_app_maket_plugins_Quick_close(JNIEnv *env, jclass cls, jlong h) {
    Engine *e = (Engine *)(intptr_t)h;
    e->env = env;
    JS_UpdateStackTop(e->rt);
    for (int i = 0; i < e->rejected; i++) { JS_FreeValue(e->ctx, e->promise[i]); JS_FreeValue(e->ctx, e->reason[i]); }
    e->rejected = 0;
    JS_FreeContext(e->ctx);
    JS_FreeRuntime(e->rt);
    (*env)->DeleteGlobalRef(env, e->host);
    free(e);
}
