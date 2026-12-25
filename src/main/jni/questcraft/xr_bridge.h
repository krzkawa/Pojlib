//
// Windowless EGL bridge used while the game renders into OpenXR swapchains.
//

#ifndef QUESTCRAFT_XR_BRIDGE_H
#define QUESTCRAFT_XR_BRIDGE_H

#include <EGL/egl.h>
#include <stdbool.h>
#include <environ/environ.h>

typedef struct {
    // Has to stay the first member, the engine casts contexts to basic_render_window_t
    basic_render_window_t base;
    EGLConfig config;
    EGLContext context;
    // EGL_NO_SURFACE unless the driver refuses surfaceless contexts
    EGLSurface surface;
} xr_render_window_t;

bool xr_init();
xr_render_window_t* xr_init_context(xr_render_window_t* share);
void xr_make_current(xr_render_window_t* bundle);
xr_render_window_t* xr_get_current();
void xr_swap_buffers();
void xr_setup_window();
void xr_swap_interval(int swapInterval);
void xr_get_window_size(int* width, int* height);

#endif //QUESTCRAFT_XR_BRIDGE_H
