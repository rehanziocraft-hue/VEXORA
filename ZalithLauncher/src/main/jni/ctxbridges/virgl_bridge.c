
#include <android/native_window.h>
#include <stdio.h>
#include <stdlib.h>
#include <stdint.h>
#include <stdbool.h>
#include <string.h>
#include <unistd.h>
#include <pthread.h>
#include <dlfcn.h>

#include "environ/environ.h"
#include "virgl_bridge.h"
#include "egl_loader.h"
#include "osmesa_loader.h"
#include "renderer_config.h"

int (*vtest_main_p)(int argc, char **argv) = NULL;
void (*vtest_swap_buffers_p)(void) = NULL;

static OSMesaContext virgl_context = NULL;

static void *virgl_framebuffer = NULL;
static int virgl_fb_width = 0;
static int virgl_fb_height = 0;

static void *virgl_library_handle = NULL;

static EGLDisplay virgl_egl_display = EGL_NO_DISPLAY;
static EGLSurface virgl_egl_surface = EGL_NO_SURFACE;
static EGLConfig virgl_egl_config = NULL;

static pthread_t virgl_thread;
static bool virgl_thread_started = false;
static bool onMakeCurrent = false;

static EGLint virgl_get_egl_error(void) {
    return eglGetError_p != NULL ? eglGetError_p() : EGL_SUCCESS;
}

static bool virgl_egl_ready(void) {
    return eglGetDisplay_p != NULL &&
           eglInitialize_p != NULL &&
           eglChooseConfig_p != NULL &&
           eglGetConfigAttrib_p != NULL &&
           eglBindAPI_p != NULL &&
           eglCreateWindowSurface_p != NULL &&
           eglCreateContext_p != NULL &&
           eglMakeCurrent_p != NULL &&
           eglSwapInterval_p != NULL;
}

static bool virgl_osmesa_ready(void) {
    return OSMesaCreateContext_p != NULL &&
           OSMesaMakeCurrent_p != NULL &&
           OSMesaDestroyContext_p != NULL &&
           OSMesaPixelStore_p != NULL &&
           glClearColor_p != NULL &&
           glClear_p != NULL &&
           glFinish_p != NULL &&
           glGetString_p != NULL;
}

static void *virgl_ensure_framebuffer(int width, int height) {
    if (width <= 0 || height <= 0) {
        return NULL;
    }

    size_t w = (size_t) width;
    size_t h = (size_t) height;

    if (w > SIZE_MAX / h / 4) {
        return NULL;
    }

    if (virgl_framebuffer != NULL &&
        virgl_fb_width == width &&
        virgl_fb_height == height) {
        return virgl_framebuffer;
    }

    void *buffer = calloc(w * h, 4);

    if (buffer == NULL) {
        fprintf(stderr,
                "VirGL: framebuffer allocation failed (%dx%d)\n",
                width, height);
        return NULL;
    }

    free(virgl_framebuffer);

    virgl_framebuffer = buffer;
    virgl_fb_width = width;
    virgl_fb_height = height;

    return virgl_framebuffer;
}

static void *virgl_egl_thread(void *argument) {
    EGLContext context = (EGLContext) argument;

    if (virgl_egl_display == EGL_NO_DISPLAY ||
        virgl_egl_surface == EGL_NO_SURFACE ||
        context == EGL_NO_CONTEXT ||
        eglMakeCurrent_p == NULL ||
        vtest_main_p == NULL) {
        return NULL;
    }

    EGLBoolean result = eglMakeCurrent_p(
        virgl_egl_display,
        virgl_egl_surface,
        virgl_egl_surface,
        context
    );

    if (result != EGL_TRUE) {
        fprintf(stderr,
                "VirGL: eglMakeCurrent failed: 0x%x\n",
                virgl_get_egl_error());
        return NULL;
    }

    char *arguments[] = {
        "vtest",
        "--no-loop-or-fork",
        "--use-gles",
        NULL
    };

    fprintf(stderr, "VirGL: starting VTest server\n");

    vtest_main_p(3, arguments);

    return NULL;
}

bool loadSymbolsVirGL(void) {
    if (pojav_environ == NULL ||
        pojav_environ->config_renderer != RENDERER_VIRGL) {
        return false;
    }

    dlsym_OSMesa();
    dlsym_EGL();

    if (!virgl_egl_ready() || !virgl_osmesa_ready()) {
        fprintf(stderr,
                "VirGL: required EGL/OSMesa functions missing\n");
        return false;
    }

    if (vtest_main_p != NULL &&
        vtest_swap_buffers_p != NULL) {
        return true;
    }

    if (virgl_library_handle != NULL) {
        dlclose(virgl_library_handle);
        virgl_library_handle = NULL;
    }

    const char *native_dir = getenv("POJAV_NATIVEDIR");

    if (native_dir == NULL || native_dir[0] == '\0') {
        fprintf(stderr,
                "VirGL: POJAV_NATIVEDIR is missing\n");
        return false;
    }

    char *library_path = NULL;

    if (asprintf(
            &library_path,
            "%s/libvirgl_test_server.so",
            native_dir
        ) < 0) {
        free(library_path);
        return false;
    }

    void *handle = dlopen(
        library_path,
        RTLD_NOW | RTLD_LOCAL
    );

    free(library_path);

    if (handle == NULL) {
        const char *error = dlerror();

        fprintf(stderr,
                "VirGL: cannot load test server: %s\n",
                error != NULL ? error : "unknown error");
        return false;
    }

    dlerror();

    int (*main_function)(int, char **) =
        (int (*)(int, char **)) dlsym(handle, "vtest_main");

    const char *main_error = dlerror();

    dlerror();

    void (*swap_function)(void) =
        (void (*)(void)) dlsym(handle, "vtest_swap_buffers");

    const char *swap_error = dlerror();

    if (main_error != NULL ||
        swap_error != NULL ||
        main_function == NULL ||
        swap_function == NULL) {
        fprintf(stderr,
                "VirGL: required VTest symbols missing\n");
        dlclose(handle);
        return false;
    }

    virgl_library_handle = handle;
    vtest_main_p = main_function;
    vtest_swap_buffers_p = swap_function;

    return true;
}

int virglInit(void) {
    if (pojav_environ == NULL ||
        pojav_environ->config_renderer != RENDERER_VIRGL) {
        return 0;
    }

    if (!loadSymbolsVirGL()) {
        fprintf(stderr,
                "VirGL: symbol loading failed\n");
        return 0;
    }

    if (pojav_environ->pojavWindow == NULL) {
        fprintf(stderr,
                "VirGL: native window is NULL\n");
        return 0;
    }

    if (virgl_thread_started) {
        return 0;
    }

    virgl_egl_display = eglGetDisplay_p(EGL_DEFAULT_DISPLAY);

    if (virgl_egl_display == EGL_NO_DISPLAY) {
        fprintf(stderr,
                "VirGL: eglGetDisplay failed: 0x%x\n",
                virgl_get_egl_error());
        return 0;
    }

    EGLint major = 0;
    EGLint minor = 0;

    if (!eglInitialize_p(
            virgl_egl_display,
            &major,
            &minor)) {
        fprintf(stderr,
                "VirGL: eglInitialize failed: 0x%x\n",
                virgl_get_egl_error());
        virgl_egl_display = EGL_NO_DISPLAY;
        return 0;
    }

    static const EGLint attributes[] = {
        EGL_RED_SIZE, 8,
        EGL_GREEN_SIZE, 8,
        EGL_BLUE_SIZE, 8,
        EGL_ALPHA_SIZE, 8,
        EGL_DEPTH_SIZE, 24,
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
        EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
        EGL_NONE
    };

    EGLint config_count = 0;

    if (!eglChooseConfig_p(
            virgl_egl_display,
            attributes,
            &virgl_egl_config,
            1,
            &config_count
        ) ||
        config_count < 1 ||
        virgl_egl_config == NULL) {
        fprintf(stderr,
                "VirGL: no suitable EGL config: 0x%x\n",
                virgl_get_egl_error());
        return 0;
    }

    EGLint visual_id = 0;

    if (!eglGetConfigAttrib_p(
            virgl_egl_display,
            virgl_egl_config,
            EGL_NATIVE_VISUAL_ID,
            &visual_id)) {
        fprintf(stderr,
                "VirGL: EGL visual query failed\n");
        return 0;
    }

    if (ANativeWindow_setBuffersGeometry(
            pojav_environ->pojavWindow,
            0,
            0,
            visual_id
        ) != 0) {
        fprintf(stderr,
                "VirGL: window geometry setup failed\n");
        return 0;
    }

    if (!eglBindAPI_p(EGL_OPENGL_ES_API)) {
        fprintf(stderr,
                "VirGL: eglBindAPI failed\n");
        return 0;
    }

    virgl_egl_surface = eglCreateWindowSurface_p(
        virgl_egl_display,
        virgl_egl_config,
        pojav_environ->pojavWindow,
        NULL
    );

    if (virgl_egl_surface == EGL_NO_SURFACE) {
        fprintf(stderr,
                "VirGL: window surface creation failed: 0x%x\n",
                virgl_get_egl_error());
        return 0;
    }

    static const EGLint context_attributes[] = {
        EGL_CONTEXT_CLIENT_VERSION, 3,
        EGL_NONE
    };

    EGLContext context = eglCreateContext_p(
        virgl_egl_display,
        virgl_egl_config,
        EGL_NO_CONTEXT,
        context_attributes
    );

    if (context == EGL_NO_CONTEXT) {
        fprintf(stderr,
                "VirGL: EGL context creation failed: 0x%x\n",
                virgl_get_egl_error());
        return 0;
    }

    int thread_result = pthread_create(
        &virgl_thread,
        NULL,
        virgl_egl_thread,
        (void *) context
    );

    if (thread_result != 0) {
        fprintf(stderr,
                "VirGL: pthread_create failed: %d\n",
                thread_result);

        if (eglDestroyContext_p != NULL) {
            eglDestroyContext_p(
                virgl_egl_display,
                context
            );
        }

        return 0;
    }

    virgl_thread_started = true;
    pthread_detach(virgl_thread);

    usleep(100000);

    return 0;
}

void *virglCreateContext(void *contextSrc) {
    if (!virgl_osmesa_ready()) {
        return NULL;
    }

    OSMesaContext share = (OSMesaContext) contextSrc;

    OSMesaContext context = OSMesaCreateContext_p(
        OSMESA_RGBA,
        share
    );

    if (context == NULL) {
        fprintf(stderr,
                "VirGL: OSMesa context creation failed\n");
        return NULL;
    }

    virgl_context = context;

    return context;
}

void *virglGetCurrentContext(void) {
    return virgl_context;
}

void virglMakeCurrent(void *window) {
    (void) window;

    if (pojav_environ == NULL ||
        virgl_context == NULL ||
        !virgl_osmesa_ready()) {
        return;
    }

    int width = pojav_environ->savedWidth;
    int height = pojav_environ->savedHeight;

    void *framebuffer =
        virgl_ensure_framebuffer(width, height);

    if (framebuffer == NULL) {
        return;
    }

    if (!OSMesaMakeCurrent_p(
            virgl_context,
            framebuffer,
            GL_UNSIGNED_BYTE,
            width,
            height)) {
        fprintf(stderr,
                "VirGL: OSMesaMakeCurrent failed\n");
        return;
    }

    glClearColor_p(0.4f, 0.4f, 0.4f, 1.0f);
    glClear_p(GL_COLOR_BUFFER_BIT);

    if (!onMakeCurrent) {
        onMakeCurrent = true;

        const GLubyte *vendor = glGetString_p(GL_VENDOR);
        const GLubyte *renderer = glGetString_p(GL_RENDERER);

        fprintf(stderr,
                "VirGL vendor: %s\n",
                vendor != NULL ? (const char *) vendor : "unknown");

        fprintf(stderr,
                "VirGL renderer: %s\n",
                renderer != NULL ? (const char *) renderer : "unknown");

        virglSwapBuffers();
    }
}

void virglSwapBuffers(void) {
    if (glFinish_p == NULL ||
        vtest_swap_buffers_p == NULL) {
        return;
    }

    glFinish_p();
    vtest_swap_buffers_p();
}

void virglSwapInterval(int interval) {
    if (eglSwapInterval_p == NULL ||
        virgl_egl_display == EGL_NO_DISPLAY) {
        return;
    }

    eglSwapInterval_p(virgl_egl_display, interval);
}
