// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
//
// The graphics card on a window of Wayland's own.
//
// Java (JetBrains Runtime) opens such a window but only knows how to fill it with pixels from memory, and Skia's Linux
// build only knows how to find OpenGL through X11. This small library puts a surface of the graphics card (EGL) over the
// window's contents and answers Skia's two questions about OpenGL in X11's words. It must be loaded before Skia.
//
// cc -shared -fPIC -O2 noderaft_wayland.c -o libnoderaft_wayland.so -lwayland-client -lwayland-egl -lEGL -ldl
#define _GNU_SOURCE
#include <EGL/egl.h>
#include <dlfcn.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <wayland-client.h>
#include <wayland-egl.h>

#define SHOWN __attribute__((visibility("default")))

typedef void (*Done)(void);

typedef struct {
    struct wl_surface *surface;
    struct wl_egl_window *window;
    EGLDisplay display;
    EGLConfig config;
    EGLContext context;
    EGLSurface target;
    Done done;
} Screen;

static char failed[96];

// ---- Skia asks: is there a context, and where are the functions?

SHOWN void *glXGetCurrentContext(void) {
    void *c = eglGetCurrentContext();
    if (c != EGL_NO_CONTEXT) return c;
    static void *(*real)(void);
    if (!real) {
        void *gl = dlopen("libGL.so.1", RTLD_LAZY | RTLD_LOCAL);
        real = gl ? (void *(*)(void)) dlsym(gl, "glXGetCurrentContext") : NULL;
        if (real == glXGetCurrentContext) real = NULL;
    }
    return real ? real() : NULL;
}

typedef void (*Function)(void);

static Function find(const char *name) {
    static void *gl;
    if (eglGetCurrentContext() != EGL_NO_CONTEXT) {
        Function f = (Function) eglGetProcAddress(name);
        if (f) return f;
        if (!gl) gl = dlopen("libOpenGL.so.0", RTLD_LAZY | RTLD_LOCAL);
        if (!gl) gl = dlopen("libGL.so.1", RTLD_LAZY | RTLD_LOCAL);
        return gl ? (Function) dlsym(gl, name) : NULL;
    }
    static Function (*real)(const char *);
    if (!real) {
        void *x = dlopen("libGL.so.1", RTLD_LAZY | RTLD_LOCAL);
        real = x ? (Function (*)(const char *)) dlsym(x, "glXGetProcAddressARB") : NULL;
    }
    return real ? real(name) : NULL;
}

SHOWN Function glXGetProcAddress(const unsigned char *name) { return find((const char *) name); }

// ---- The surface

static void *fail(Screen *s, const char *what) { strncpy(failed, what, sizeof failed - 1); free(s); return NULL; }

SHOWN const char *nw_error(void) { return failed; }

/** [over] is a subsurface of [parent] that holds nothing yet; it is put above it and lives by its own time. */
SHOWN void *nw_open(struct wl_display *display, struct wl_surface *surface, struct wl_subsurface *over, struct wl_surface *parent, int width, int height, Done done) {
    Screen *s = calloc(1, sizeof *s);
    s->surface = surface; s->done = done;
    s->display = eglGetPlatformDisplay(0x31D8 /* EGL_PLATFORM_WAYLAND_KHR */, display, NULL);
    if (s->display == EGL_NO_DISPLAY) s->display = eglGetDisplay((EGLNativeDisplayType) display);
    if (s->display == EGL_NO_DISPLAY || !eglInitialize(s->display, NULL, NULL)) return fail(s, "no EGL on this screen");
    if (!eglBindAPI(EGL_OPENGL_API)) return fail(s, "EGL without OpenGL");
    const EGLint want[] = { EGL_SURFACE_TYPE, EGL_WINDOW_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_BIT, EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8,
        EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_STENCIL_SIZE, 8, EGL_NONE };
    EGLConfig all[64]; EGLint n = 0;
    if (!eglChooseConfig(s->display, want, all, 64, &n) || n < 1) return fail(s, "no fitting EGL configuration");
    s->config = all[0];
    // (exactly eight bits: larger ones, for HDR, come first)
    for (int i = 0; i < n; i++) {
        EGLint r = 0, a = 0, m = 0;
        eglGetConfigAttrib(s->display, all[i], EGL_RED_SIZE, &r); eglGetConfigAttrib(s->display, all[i], EGL_ALPHA_SIZE, &a);
        eglGetConfigAttrib(s->display, all[i], EGL_SAMPLES, &m);
        if (r == 8 && a == 8 && m == 0) { s->config = all[i]; break; }
    }
    s->context = eglCreateContext(s->display, s->config, EGL_NO_CONTEXT, NULL);
    if (s->context == EGL_NO_CONTEXT) return fail(s, "no OpenGL context");
    s->window = wl_egl_window_create(surface, width, height);
    s->target = eglCreateWindowSurface(s->display, s->config, (EGLNativeWindowType) s->window, NULL);
    if (s->target == EGL_NO_SURFACE || !eglMakeCurrent(s->display, s->target, s->target, s->context)) return fail(s, "no surface for OpenGL");
    // (the pace is set by the screen's own answers, see nw_show; a hidden window must not hold the app)
    eglSwapInterval(s->display, 0);
    wl_subsurface_place_above(over, parent);
    wl_subsurface_set_desync(over);
    return s;
}

SHOWN const char *nw_card(void) {
    const char *(*get)(unsigned) = (const char *(*)(unsigned)) find("glGetString");
    const char *r = get ? get(0x1F01) : NULL;
    return r ? r : "?";
}

SHOWN int nw_begin(Screen *s) { return eglMakeCurrent(s->display, s->target, s->target, s->context); }

SHOWN void nw_size(Screen *s, int width, int height) { wl_egl_window_resize(s->window, width, height, 0, 0); }

static void frame_done(void *data, struct wl_callback *callback, uint32_t time) {
    Screen *s = data;
    (void) time;
    wl_callback_destroy(callback);
    s->done();
}

static const struct wl_callback_listener frame_listener = { frame_done };

/** Shows what has been drawn; done() is called when the screen is ready for the next picture. */
SHOWN int nw_show(Screen *s) {
    struct wl_callback *c = wl_surface_frame(s->surface);
    wl_callback_add_listener(c, &frame_listener, s);
    return eglSwapBuffers(s->display, s->target);
}

SHOWN void nw_close(Screen *s) {
    eglMakeCurrent(s->display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    eglDestroySurface(s->display, s->target);
    wl_egl_window_destroy(s->window);
    eglDestroyContext(s->display, s->context);
}
