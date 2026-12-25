//
// Windowless EGL bridge used while the game renders into OpenXR swapchains.
//
// Unity owns the activity's surface, and Vivecraft submits its frames through OpenXR, so there is
// no ANativeWindow for Amethyst's gl_bridge to draw to. This keeps the behaviour of the previous
// QuestCraft bridge: a surfaceless GLES 3 context whose buffer swaps do nothing.
//

#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include <ctxbridges/egl_loader.h>
#include "xr_bridge.h"

#define TAG "XRBridge"
#include <log.h>

#define DEFAULT_WINDOW_WIDTH 1280
#define DEFAULT_WINDOW_HEIGHT 720

static __thread xr_render_window_t* currentBundle;
static EGLDisplay xrDisplay = EGL_NO_DISPLAY;

static int read_dimension(const char* name, int fallback) {
    const char* value = getenv(name);
    if (value == NULL) return fallback;
    long parsed = strtol(value, NULL, 10);
    return parsed > 0 && parsed <= INT16_MAX ? (int) parsed : fallback;
}

void xr_get_window_size(int* width, int* height) {
    *width = read_dimension("QUESTCRAFT_WINDOW_WIDTH", DEFAULT_WINDOW_WIDTH);
    *height = read_dimension("QUESTCRAFT_WINDOW_HEIGHT", DEFAULT_WINDOW_HEIGHT);
}

bool xr_init() {
    if (!dlsym_EGL()) return false;
    xrDisplay = eglGetDisplay_p(EGL_DEFAULT_DISPLAY);
    if (xrDisplay == EGL_NO_DISPLAY) {
        printf("XRBridge: eglGetDisplay failed: %04x\n", eglGetError_p());
        return false;
    }
    if (!eglInitialize_p(xrDisplay, NULL, NULL)) {
        printf("XRBridge: eglInitialize failed: %04x\n", eglGetError_p());
        return false;
    }
    printf("XRBridge: Initialized, display=%p\n", xrDisplay);
    return true;
}

xr_render_window_t* xr_init_context(xr_render_window_t* share) {
    const EGLint config_attributes[] = {
            EGL_RED_SIZE, 8,
            EGL_GREEN_SIZE, 8,
            EGL_BLUE_SIZE, 8,
            EGL_ALPHA_SIZE, 8,
            // Minecraft requires 24 bits
            EGL_DEPTH_SIZE, 24,
            EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
            EGL_SURFACE_TYPE, EGL_PBUFFER_BIT,
            EGL_NONE
    };
    const EGLint context_attributes[] = {EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE};

    EGLConfig config;
    EGLint config_count = 0;
    if (!eglChooseConfig_p(xrDisplay, config_attributes, &config, 1, &config_count) || config_count < 1) {
        printf("XRBridge: No matching EGL config: %04x\n", eglGetError_p());
        return NULL;
    }
    if (!eglBindAPI_p(EGL_OPENGL_ES_API)) {
        printf("XRBridge: eglBindAPI failed: %04x\n", eglGetError_p());
        return NULL;
    }
    EGLContext context = eglCreateContext_p(xrDisplay, config,
                                            share == NULL ? EGL_NO_CONTEXT : share->context,
                                            context_attributes);
    if (context == EGL_NO_CONTEXT) {
        printf("XRBridge: eglCreateContext failed: %04x\n", eglGetError_p());
        return NULL;
    }

    xr_render_window_t* bundle = calloc(1, sizeof(xr_render_window_t));
    if (bundle == NULL) {
        eglDestroyContext_p(xrDisplay, context);
        return NULL;
    }
    bundle->config = config;
    bundle->context = context;
    bundle->surface = EGL_NO_SURFACE;
    return bundle;
}

xr_render_window_t* xr_get_current() {
    return currentBundle;
}

static bool make_bundle_current(xr_render_window_t* bundle) {
    return eglMakeCurrent_p(xrDisplay, bundle->surface, bundle->surface, bundle->context) == EGL_TRUE;
}

void xr_make_current(xr_render_window_t* bundle) {
    if (bundle == NULL) {
        if (eglMakeCurrent_p(xrDisplay, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)) {
            currentBundle = NULL;
        }
        return;
    }

    if (!make_bundle_current(bundle)) {
        EGLint error = eglGetError_p();
        // Drivers without EGL_KHR_surfaceless_context answer EGL_BAD_MATCH
        if (bundle->surface != EGL_NO_SURFACE || error != EGL_BAD_MATCH) {
            printf("XRBridge: eglMakeCurrent failed: %04x\n", error);
            return;
        }
        printf("XRBridge: Surfaceless context refused, using a 1x1 pbuffer\n");
        const EGLint pbuffer_attributes[] = {EGL_WIDTH, 1, EGL_HEIGHT, 1, EGL_NONE};
        bundle->surface = eglCreatePbufferSurface_p(xrDisplay, bundle->config, pbuffer_attributes);
        if (bundle->surface == EGL_NO_SURFACE || !make_bundle_current(bundle)) {
            printf("XRBridge: pbuffer fallback failed: %04x\n", eglGetError_p());
            return;
        }
    }
    currentBundle = bundle;
}

void xr_swap_buffers() {
    // Frames are presented by xrEndFrame
}

void xr_setup_window() {
    // There is no window to attach
}

void xr_swap_interval(int swapInterval) {
    // xrWaitFrame paces the game. An interval set here would only apply to a window surface.
    (void) swapInterval;
}
