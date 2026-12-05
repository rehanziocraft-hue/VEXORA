
#include <EGL/egl.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <string.h>
#include <malloc.h>
#include <stdlib.h>
#include <dlfcn.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <limits.h>
#include <environ/environ.h>
#include <unistd.h>
#include "gl_bridge.h"
#include "egl_loader.h"

static const char* g_LogTag = "GLBridge";
static __thread gl_render_window_t* currentBundle;
static EGLDisplay g_EglDisplay = EGL_NO_DISPLAY;

static bool egl_functions_ready(void) {
    return eglGetDisplay_p != NULL &&
           eglInitialize_p != NULL &&
           eglGetError_p != NULL &&
           eglChooseConfig_p != NULL &&
           eglGetConfigAttrib_p != NULL &&
           eglBindAPI_p != NULL &&
           eglCreateContext_p != NULL &&
           eglCreatePbufferSurface_p != NULL &&
           eglCreateWindowSurface_p != NULL &&
           eglDestroyContext_p != NULL &&
           eglDestroySurface_p != NULL &&
           eglMakeCurrent_p != NULL &&
           eglSwapBuffers_p != NULL &&
           eglSwapInterval_p != NULL &&
           eglTerminate_p != NULL &&
           eglQuerySurface_p != NULL;
}

static EGLBoolean bridge_eglMakeCurrent(
    EGLDisplay dpy,
    EGLSurface draw,
    EGLSurface read,
    EGLContext ctx
) {
    if (sfpew_eglMakeCurrent_p != NULL)
        return sfpew_eglMakeCurrent_p(dpy, draw, read, ctx);

    return eglMakeCurrent_p(dpy, draw, read, ctx);
}

static EGLBoolean bridge_eglSwapBuffers(
    EGLDisplay dpy,
    EGLSurface draw
) {
    if (sfpew_eglSwapBuffers_p != NULL)
        return sfpew_eglSwapBuffers_p(dpy, draw);

    return eglSwapBuffers_p(dpy, draw);
}

static EGLContext bridge_eglCreateContext(
    EGLDisplay dpy,
    EGLConfig config,
    EGLContext share_list,
    const EGLint *attrib_list
) {
    if (sfpew_eglCreateContext_p != NULL)
        return sfpew_eglCreateContext_p(
            dpy, config, share_list, attrib_list
        );

    return eglCreateContext_p(
        dpy, config, share_list, attrib_list
    );
}

bool gl_init(void) {
    dlsym_EGL();

    if (!egl_functions_ready()) {
        __android_log_print(
            ANDROID_LOG_ERROR,
            g_LogTag,
            "EGL initialization failed: required symbols are missing"
        );
        return false;
    }

    g_EglDisplay = eglGetDisplay_p(EGL_DEFAULT_DISPLAY);

    if (g_EglDisplay == EGL_NO_DISPLAY) {
        __android_log_print(
            ANDROID_LOG_ERROR,
            g_LogTag,
            "eglGetDisplay failed: %04x",
            eglGetError_p()
        );
        return false;
    }

    if (eglInitialize_p(g_EglDisplay, NULL, NULL) != EGL_TRUE) {
        __android_log_print(
            ANDROID_LOG_ERROR,
            g_LogTag,
            "eglInitialize failed: %04x",
            eglGetError_p()
        );

        g_EglDisplay = EGL_NO_DISPLAY;
        return false;
    }

    __android_log_print(
        ANDROID_LOG_INFO,
        g_LogTag,
        "EGL initialized successfully"
    );

    return true;
}

gl_render_window_t* gl_get_current(void) {
    return currentBundle;
}

static void gl4esi_get_display_dimensions(int* width, int* height) {
    if (width == NULL || height == NULL)
        return;

    if (currentBundle == NULL || currentBundle->surface == EGL_NO_SURFACE)
        goto zero;

    if (!eglQuerySurface_p(
            g_EglDisplay, currentBundle->surface, EGL_WIDTH, width
        ) ||
        !eglQuerySurface_p(
            g_EglDisplay, currentBundle->surface, EGL_HEIGHT, height
        )) {
        goto zero;
    }

    return;

zero:
    *width = 0;
    *height = 0;
}

gl_render_window_t* gl_init_context(gl_render_window_t* share) {
    if (g_EglDisplay == EGL_NO_DISPLAY)
        return NULL;

    gl_render_window_t* bundle =
        malloc(sizeof(gl_render_window_t));

    if (bundle == NULL) {
        __android_log_print(
            ANDROID_LOG_ERROR, g_LogTag,
            "Unable to allocate render window"
        );
        return NULL;
    }

    memset(bundle, 0, sizeof(gl_render_window_t));

    EGLint egl_attributes[] = {
        EGL_BLUE_SIZE, 8,
        EGL_GREEN_SIZE, 8,
        EGL_RED_SIZE, 8,
        EGL_ALPHA_SIZE, 8,
        EGL_DEPTH_SIZE, 24,
        EGL_SURFACE_TYPE,
        EGL_WINDOW_BIT | EGL_PBUFFER_BIT,
        EGL_RENDERABLE_TYPE,
        EGL_OPENGL_ES2_BIT,
        EGL_NONE
    };

    EGLint num_configs = 0;

    if (eglChooseConfig_p(
            g_EglDisplay, egl_attributes, NULL, 0, &num_configs
        ) != EGL_TRUE || num_configs <= 0) {
        __android_log_print(
            ANDROID_LOG_ERROR, g_LogTag,
            "eglChooseConfig failed: %04x",
            eglGetError_p()
        );
        free(bundle);
        return NULL;
    }

    if (eglChooseConfig_p(
            g_EglDisplay, egl_attributes,
            &bundle->config, 1, &num_configs
        ) != EGL_TRUE || num_configs <= 0) {
        __android_log_print(
            ANDROID_LOG_ERROR, g_LogTag,
            "Unable to select EGL config: %04x",
            eglGetError_p()
        );
        free(bundle);
        return NULL;
    }

    if (eglGetConfigAttrib_p(
            g_EglDisplay, bundle->config,
            EGL_NATIVE_VISUAL_ID, &bundle->format
        ) != EGL_TRUE) {
        __android_log_print(
            ANDROID_LOG_ERROR, g_LogTag,
            "eglGetConfigAttrib failed: %04x",
            eglGetError_p()
        );
        free(bundle);
        return NULL;
    }

    const char* renderer = getenv("POJAV_RENDERER");
    EGLBoolean bindResult;

    if (renderer != NULL &&
        strncmp(renderer, "opengles3_desktopgl", 19) == 0) {
        printf("EGLBridge: Binding to OpenGL\n");
        bindResult = eglBindAPI_p(EGL_OPENGL_API);
    } else {
        printf("EGLBridge: Binding to OpenGL ES\n");
        bindResult = eglBindAPI_p(EGL_OPENGL_ES_API);
    }

    if (bindResult != EGL_TRUE) {
        __android_log_print(
            ANDROID_LOG_ERROR, g_LogTag,
            "eglBindAPI failed: %04x",
            eglGetError_p()
        );
        free(bundle);
        return NULL;
    }

    const char* libgl_es_str = getenv("LIBGL_ES");
    long libgl_es_value = libgl_es_str != NULL
        ? strtol(libgl_es_str, NULL, 0)
        : 2;

    if (libgl_es_value < 1 || libgl_es_value > INT16_MAX)
        libgl_es_value = 2;

    EGLint egl_context_attributes[] = {
        EGL_CONTEXT_CLIENT_VERSION,
        (EGLint) libgl_es_value,
        EGL_NONE
    };

    EGLContext share_context =
        share == NULL ? EGL_NO_CONTEXT : share->context;

    bundle->context = bridge_eglCreateContext(
        g_EglDisplay,
        bundle->config,
        share_context,
        egl_context_attributes
    );

    if (bundle->context == EGL_NO_CONTEXT) {
        __android_log_print(
            ANDROID_LOG_ERROR, g_LogTag,
            "eglCreateContext failed: %04x",
            eglGetError_p()
        );
        free(bundle);
        return NULL;
    }

    return bundle;
}

void gl_swap_surface(gl_render_window_t* bundle) {
    if (bundle == NULL)
        return;

    if (bundle->newNativeSurface != NULL) {
        __android_log_print(
            ANDROID_LOG_INFO, g_LogTag,
            "Switching to new native surface"
        );

        bundle->nativeSurface = bundle->newNativeSurface;
        bundle->newNativeSurface = NULL;

        ANativeWindow_acquire(bundle->nativeSurface);

        ANativeWindow_setBuffersGeometry(
            bundle->nativeSurface, 0, 0, bundle->format
        );

        bundle->surface = eglCreateWindowSurface_p(
            g_EglDisplay,
            bundle->config,
            bundle->nativeSurface,
            NULL
        );

        if (bundle->surface == EGL_NO_SURFACE) {
            __android_log_print(
                ANDROID_LOG_ERROR, g_LogTag,
                "eglCreateWindowSurface failed: %04x",
                eglGetError_p()
            );
        }

        return;
    }

    usleep(750000);

    if (pojav_environ == NULL ||
        pojav_environ->pojavWindow == NULL) {
        __android_log_print(
            ANDROID_LOG_WARN, g_LogTag,
            "No native window available"
        );
    } else {
        int32_t width =
            ANativeWindow_getWidth(pojav_environ->pojavWindow);
        int32_t height =
            ANativeWindow_getHeight(pojav_environ->pojavWindow);

        if (width > 0 || height > 0) {
            if (bundle->nativeSurface != NULL) {
                ANativeWindow_release(bundle->nativeSurface);
            }

            if (bundle->surface != EGL_NO_SURFACE) {
                eglDestroySurface_p(g_EglDisplay, bundle->surface);
            }
        }
    }

    __android_log_print(
        ANDROID_LOG_INFO, g_LogTag,
        "Switching to 1x1 pbuffer surface"
    );

    bundle->nativeSurface = NULL;

    const EGLint pbuffer_attrs[] = {
        EGL_WIDTH, 1,
        EGL_HEIGHT, 1,
        EGL_NONE
    };

    bundle->surface = eglCreatePbufferSurface_p(
        g_EglDisplay,
        bundle->config,
        pbuffer_attrs
    );
}

void gl_make_current(gl_render_window_t* bundle) {
    if (g_EglDisplay == EGL_NO_DISPLAY)
        return;

    if (bundle == NULL) {
        if (bridge_eglMakeCurrent(
                g_EglDisplay,
                EGL_NO_SURFACE,
                EGL_NO_SURFACE,
                EGL_NO_CONTEXT
            )) {
            currentBundle = NULL;
        }
        return;
    }

    if (pojav_environ == NULL)
        return;

    bool hasSetMainWindow = false;

    if (pojav_environ->mainWindowBundle == NULL) {
        pojav_environ->mainWindowBundle =
            (basic_render_window_t*) bundle;

        pojav_environ->mainWindowBundle->newNativeSurface =
            pojav_environ->pojavWindow;

        hasSetMainWindow = true;
    }

    if (bundle->surface == EGL_NO_SURFACE)
        gl_swap_surface(bundle);

    if (bundle->surface == EGL_NO_SURFACE)
        return;

    if (bridge_eglMakeCurrent(
            g_EglDisplay,
            bundle->surface,
            bundle->surface,
            bundle->context
        )) {
        currentBundle = bundle;
    } else {
        if (hasSetMainWindow) {
            pojav_environ->mainWindowBundle->newNativeSurface = NULL;
            gl_swap_surface(
                (gl_render_window_t*) pojav_environ->mainWindowBundle
            );
            pojav_environ->mainWindowBundle = NULL;
        }

        __android_log_print(
            ANDROID_LOG_ERROR, g_LogTag,
            "eglMakeCurrent failed: %04x",
            eglGetError_p()
        );
    }
}

void gl_swap_buffers(void) {
    if (currentBundle == NULL ||
        g_EglDisplay == EGL_NO_DISPLAY)
        return;

    if (currentBundle->state == STATE_RENDERER_NEW_WINDOW) {
        bridge_eglMakeCurrent(
            g_EglDisplay,
            EGL_NO_SURFACE,
            EGL_NO_SURFACE,
            EGL_NO_CONTEXT
        );

        gl_swap_surface(currentBundle);

        if (currentBundle->surface != EGL_NO_SURFACE) {
            bridge_eglMakeCurrent(
                g_EglDisplay,
                currentBundle->surface,
                currentBundle->surface,
                currentBundle->context
            );
        }

        currentBundle->state = STATE_RENDERER_ALIVE;
    }

    if (currentBundle->surface != EGL_NO_SURFACE) {
        if (!bridge_eglSwapBuffers(
                g_EglDisplay, currentBundle->surface
            ) && eglGetError_p() == EGL_BAD_SURFACE) {

            bridge_eglMakeCurrent(
                g_EglDisplay,
                EGL_NO_SURFACE,
                EGL_NO_SURFACE,
                EGL_NO_CONTEXT
            );

            currentBundle->newNativeSurface = NULL;
            gl_swap_surface(currentBundle);

            if (currentBundle->surface != EGL_NO_SURFACE) {
                bridge_eglMakeCurrent(
                    g_EglDisplay,
                    currentBundle->surface,
                    currentBundle->surface,
                    currentBundle->context
                );
            }

            if (currentBundle->nativeSurface != NULL &&
                currentBundle->state == STATE_RENDERER_NEW_WINDOW) {
                currentBundle->state = STATE_RENDERER_ALIVE;
            }

            __android_log_print(
                ANDROID_LOG_INFO, g_LogTag,
                "The window has died, awaiting window change"
            );
        }
    }
}

void gl_setup_window(void) {
    if (pojav_environ == NULL)
        return;

    if (pojav_environ->mainWindowBundle != NULL) {
        pojav_environ->mainWindowBundle->state =
            STATE_RENDERER_NEW_WINDOW;

        pojav_environ->mainWindowBundle->newNativeSurface =
            pojav_environ->pojavWindow;
    }
}

void gl_swap_interval(int swapInterval) {
    if (g_EglDisplay == EGL_NO_DISPLAY ||
        eglSwapInterval_p == NULL)
        return;

    eglSwapInterval_p(g_EglDisplay, swapInterval);
}

JNIEXPORT void JNICALL
Java_org_lwjgl_opengl_PojavRendererInit_nativeInitGl4esInternals(
    JNIEnv *env,
    jclass clazz,
    jobject function_provider
) {
    if (env == NULL || function_provider == NULL)
        return;

    __android_log_print(
        ANDROID_LOG_INFO, g_LogTag,
        "GL4ES internals initializing..."
    );

    jclass funcProviderClass =
        (*env)->GetObjectClass(env, function_provider);

    if (funcProviderClass == NULL)
        return;

    jmethodID method_getFunctionAddress =
        (*env)->GetMethodID(
            env,
            funcProviderClass,
            "getFunctionAddress",
            "(Ljava/lang/CharSequence;)J"
        );

    if (method_getFunctionAddress == NULL) {
        (*env)->DeleteLocalRef(env, funcProviderClass);
        return;
    }

#define GETSYM(N) \
    ((void (*)(void (*)(int*, int*))) \
    (uintptr_t) (*env)->CallLongMethod( \
        env, function_provider, method_getFunctionAddress, \
        (*env)->NewStringUTF(env, N)))

    void (*set_getmainfbsize)(
        void (*new_getMainFBSize)(int*, int*)
    ) = GETSYM("set_getmainfbsize");

    if (!(*env)->ExceptionCheck(env) &&
        set_getmainfbsize != NULL) {
        set_getmainfbsize(gl4esi_get_display_dimensions);
    }

    if ((*env)->ExceptionCheck(env))
        (*env)->ExceptionClear(env);

#undef GETSYM

    (*env)->DeleteLocalRef(env, funcProviderClass);
}
