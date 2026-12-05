
#include <malloc.h>
#include <stdlib.h>
#include <string.h>
#include <stdbool.h>
#include <android/log.h>
#include <android/native_window.h>

#include "environ/environ.h"
#include "osm_bridge.h"

static const char* g_LogTag = "GLBridge";
static __thread osm_render_window_t* currentBundle;

static char no_render_buffer[4];
static bool hasSetNoRendererBuffer = false;

static bool osmesa_ready(void) {
    return OSMesaMakeCurrent_p != NULL &&
           OSMesaCreateContext_p != NULL &&
           OSMesaDestroyContext_p != NULL &&
           OSMesaPixelStore_p != NULL &&
           glFinish_p != NULL;
}

bool osm_init(void) {
    dlsym_OSMesa();

    if (!osmesa_ready()) {
        __android_log_print(
            ANDROID_LOG_ERROR,
            g_LogTag,
            "OSMesa initialization failed: required functions missing"
        );
        return false;
    }

    return true;
}

osm_render_window_t* osm_get_current(void) {
    return currentBundle;
}

osm_render_window_t* osm_init_context(osm_render_window_t* share) {
    if (!osmesa_ready()) {
        return NULL;
    }

    osm_render_window_t* render_window =
        calloc(1, sizeof(osm_render_window_t));

    if (render_window == NULL) {
        return NULL;
    }

    OSMesaContext share_context = NULL;

    if (share != NULL) {
        share_context = share->context;
    }

    OSMesaContext context =
        OSMesaCreateContext_p(GL_RGBA, share_context);

    if (context == NULL) {
        free(render_window);
        return NULL;
    }

    render_window->context = context;
    return render_window;
}

void osm_set_no_render_buffer(ANativeWindow_Buffer* buffer) {
    if (buffer == NULL) {
        return;
    }

    buffer->bits = no_render_buffer;
    buffer->width = 1;
    buffer->height = 1;
    buffer->stride = 1;
}

static void osm_swap_surfaces(osm_render_window_t* bundle) {
    if (bundle == NULL) {
        return;
    }

    if (bundle->nativeSurface != NULL &&
        bundle->newNativeSurface != bundle->nativeSurface) {

        if (!bundle->disable_rendering) {
            ANativeWindow_unlockAndPost(bundle->nativeSurface);
        }

        ANativeWindow_release(bundle->nativeSurface);
        bundle->nativeSurface = NULL;
    }

    if (bundle->newNativeSurface != NULL) {
        bundle->nativeSurface = bundle->newNativeSurface;
        bundle->newNativeSurface = NULL;

        ANativeWindow_acquire(bundle->nativeSurface);

        ANativeWindow_setBuffersGeometry(
            bundle->nativeSurface,
            0,
            0,
            WINDOW_FORMAT_RGBX_8888
        );

        bundle->disable_rendering = false;
        return;
    }

    bundle->nativeSurface = NULL;
    osm_set_no_render_buffer(&bundle->buffer);
    bundle->disable_rendering = true;
}

static void osm_release_window(void) {
    if (currentBundle == NULL) {
        return;
    }

    currentBundle->newNativeSurface = NULL;
    osm_swap_surfaces(currentBundle);

    if (currentBundle->nativeSurface != NULL &&
        currentBundle->state == STATE_RENDERER_NEW_WINDOW) {
        currentBundle->state = STATE_RENDERER_ALIVE;
    }
}

static bool osm_apply_current_ll(void) {
    if (currentBundle == NULL || !osmesa_ready()) {
        return false;
    }

    ANativeWindow_Buffer* buffer = &currentBundle->buffer;

    if (buffer->bits == NULL ||
        buffer->width <= 0 ||
        buffer->height <= 0) {
        return false;
    }

    if (!OSMesaMakeCurrent_p(
            currentBundle->context,
            buffer->bits,
            GL_UNSIGNED_BYTE,
            buffer->width,
            buffer->height)) {
        return false;
    }

    if (buffer->stride != currentBundle->last_stride) {
        OSMesaPixelStore_p(OSMESA_ROW_LENGTH, buffer->stride);
        currentBundle->last_stride = buffer->stride;
    }

    return true;
}

void osm_make_current(osm_render_window_t* bundle) {
    if (!osmesa_ready()) {
        return;
    }

    if (bundle == NULL) {
        OSMesaMakeCurrent_p(NULL, NULL, 0, 0, 0);
        currentBundle = NULL;
        return;
    }

    currentBundle = bundle;

    if (pojav_environ == NULL) {
        return;
    }

    bool hasSetMainWindow = false;

    if (pojav_environ->mainWindowBundle == NULL) {
        pojav_environ->mainWindowBundle =
            (basic_render_window_t*) bundle;

        pojav_environ->mainWindowBundle->newNativeSurface =
            pojav_environ->pojavWindow;

        hasSetMainWindow = true;
    }

    if (bundle->nativeSurface == NULL) {
        osm_swap_surfaces(bundle);

        if (hasSetMainWindow) {
            pojav_environ->mainWindowBundle->state =
                STATE_RENDERER_ALIVE;
        }
    }

    if (!hasSetNoRendererBuffer) {
        osm_set_no_render_buffer(&bundle->buffer);
        hasSetNoRendererBuffer = true;
    }

    if (osm_apply_current_ll()) {
        OSMesaPixelStore_p(OSMESA_Y_UP, 0);
    }
}

void osm_swap_buffers(void) {
    if (currentBundle == NULL || !osmesa_ready()) {
        return;
    }

    if (currentBundle->state == STATE_RENDERER_NEW_WINDOW) {
        osm_swap_surfaces(currentBundle);
        currentBundle->state = STATE_RENDERER_ALIVE;
    }

    if (currentBundle->nativeSurface != NULL &&
        !currentBundle->disable_rendering) {

        if (ANativeWindow_lock(
                currentBundle->nativeSurface,
                &currentBundle->buffer,
                NULL) != 0) {
            osm_release_window();
        }
    }

    if (!osm_apply_current_ll()) {
        return;
    }

    glFinish_p();

    if (currentBundle->nativeSurface != NULL &&
        !currentBundle->disable_rendering) {

        if (ANativeWindow_unlockAndPost(
                currentBundle->nativeSurface) != 0) {
            osm_release_window();
        }
    }
}

void osm_setup_window(void) {
    if (pojav_environ == NULL ||
        pojav_environ->mainWindowBundle == NULL) {
        return;
    }

    pojav_environ->mainWindowBundle->state =
        STATE_RENDERER_NEW_WINDOW;

    pojav_environ->mainWindowBundle->newNativeSurface =
        pojav_environ->pojavWindow;
}

void osm_swap_interval(int swapInterval) {
    if (pojav_environ == NULL ||
        pojav_environ->mainWindowBundle == NULL) {
        return;
    }

    if (pojav_environ->mainWindowBundle->nativeSurface != NULL) {
        setNativeWindowSwapInterval(
            pojav_environ->mainWindowBundle->nativeSurface,
            swapInterval
        );
    }
}
