
#include <jni.h>
#include <assert.h>
#include <dlfcn.h>

#include <stdbool.h>
#include <stdint.h>
#include <inttypes.h>
#include <errno.h>
#include <stdio.h>
#include <stdlib.h>
#include <sys/types.h>
#include <unistd.h>
#include <string.h>
#include <time.h>

#include <EGL/egl.h>
#include <GL/osmesa.h>

#include "ctxbridges/egl_loader.h"
#include "ctxbridges/osmesa_loader.h"
#include "ctxbridges/renderer_config.h"
#include "ctxbridges/virgl_bridge.h"
#include "driver_helper/nsbypass.h"

#ifdef GLES_TEST
#include <GLES2/gl2.h>
#endif

#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/rect.h>
#include <environ/environ.h>
#include <android/dlext.h>

#include "utils.h"
#include "ctxbridges/bridge_tbl.h"
#include "ctxbridges/osm_bridge.h"

#define GLFW_CLIENT_API 0x22001
#define GLFW_NO_API 0
#define GLFW_OPENGL_API 0x30001

#define EXTERNAL_API __attribute__((used))
#define ABI_COMPAT __attribute__((unused))

EGLConfig config;
struct PotatoBridge potatoBridge;

static int lastSwapInterval = -1;

void* loadTurnipVulkan(
        const char* driver_path,
        const char* native_dir,
        const char* cache_dir
);

void calculateFPS(void);

extern void updateMonitorSize(int width, int height);
extern jboolean ensureGlfwNativeBridgeInitialized(
        JNIEnv *env,
        jclass glfwClass
);

static const char *get_renderer_name(void) {
    const char *renderer = getenv("POJAV_RENDERER");

    if (renderer == NULL || renderer[0] == '\0') {
        printf("EGLBridge: POJAV_RENDERER is missing; using opengles\n");
        return "opengles";
    }

    return renderer;
}

EXTERNAL_API void pojavTerminate(void) {
    printf("EGLBridge: Terminating\n");

    if (pojav_environ == NULL) {
        printf("EGLBridge: Environment unavailable during termination\n");
        return;
    }

    switch (pojav_environ->config_renderer) {
        case RENDERER_GL4ES: {
            EGLBoolean (*terminate_make_current)(
                    EGLDisplay,
                    EGLSurface,
                    EGLSurface,
                    EGLContext
            ) = sfpew_eglMakeCurrent_p != NULL
                ? sfpew_eglMakeCurrent_p
                : eglMakeCurrent_p;

            if (terminate_make_current != NULL &&
                potatoBridge.eglDisplay != EGL_NO_DISPLAY) {
                terminate_make_current(
                        potatoBridge.eglDisplay,
                        EGL_NO_SURFACE,
                        EGL_NO_SURFACE,
                        EGL_NO_CONTEXT
                );
            }

            if (eglDestroySurface_p != NULL &&
                potatoBridge.eglDisplay != EGL_NO_DISPLAY &&
                potatoBridge.eglSurface != EGL_NO_SURFACE) {
                eglDestroySurface_p(
                        potatoBridge.eglDisplay,
                        potatoBridge.eglSurface
                );
            }

            EGLBoolean (*terminate_destroy_context)(
                    EGLDisplay,
                    EGLContext
            ) = sfpew_eglDestroyContext_p != NULL
                ? sfpew_eglDestroyContext_p
                : eglDestroyContext_p;

            if (terminate_destroy_context != NULL &&
                potatoBridge.eglDisplay != EGL_NO_DISPLAY &&
                potatoBridge.eglContext != EGL_NO_CONTEXT) {
                terminate_destroy_context(
                        potatoBridge.eglDisplay,
                        potatoBridge.eglContext
                );
            }

            if (eglTerminate_p != NULL &&
                potatoBridge.eglDisplay != EGL_NO_DISPLAY) {
                eglTerminate_p(potatoBridge.eglDisplay);
            }

            if (eglReleaseThread_p != NULL) {
                eglReleaseThread_p();
            }

            potatoBridge.eglContext = EGL_NO_CONTEXT;
            potatoBridge.eglDisplay = EGL_NO_DISPLAY;
            potatoBridge.eglSurface = EGL_NO_SURFACE;
        } break;

        case RENDERER_VK_ZINK:
        case RENDERER_VIRGL:
            /* Renderer-specific cleanup is handled by its own bridge. */
            break;

        default:
            break;
    }
}

JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_setupBridgeWindow(
        JNIEnv* env,
        ABI_COMPAT jclass clazz,
        jobject surface
) {
    if (env == NULL || surface == NULL || pojav_environ == NULL) {
        printf("EGLBridge: Invalid window setup arguments\n");
        return;
    }

    bool windowRecreated = pojav_environ->pojavWindow != NULL;

    ANativeWindow *newWindow = ANativeWindow_fromSurface(env, surface);

    if (newWindow == NULL) {
        printf("EGLBridge: ANativeWindow_fromSurface failed\n");
        return;
    }

    ANativeWindow *oldWindow = pojav_environ->pojavWindow;
    pojav_environ->pojavWindow = newWindow;

    if (windowRecreated &&
        pojav_environ->config_renderer != RENDERER_VULKAN) {

        if (lastSwapInterval >= 0) {
            setNativeWindowSwapInterval(newWindow, lastSwapInterval);
        } else if (getenv("POJAV_VSYNC_IN_ZINK") == NULL) {
            setNativeWindowSwapInterval(newWindow, 0);
        }
    }

    if (br_setup_window != NULL) {
        br_setup_window();
    }

    if (oldWindow != NULL) {
        ANativeWindow_release(oldWindow);
    }
}

JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_releaseBridgeWindow(
        ABI_COMPAT JNIEnv *env,
        ABI_COMPAT jclass clazz
) {
    if (pojav_environ == NULL ||
        pojav_environ->pojavWindow == NULL) {
        return;
    }

    ANativeWindow_release(pojav_environ->pojavWindow);
    pojav_environ->pojavWindow = NULL;
}

EXTERNAL_API void* pojavGetCurrentContext(void) {
    if (pojav_environ == NULL) {
        return NULL;
    }

    if (pojav_environ->config_renderer == RENDERER_VIRGL) {
        return virglGetCurrentContext();
    }

    if (br_get_current == NULL) {
        return NULL;
    }

    return br_get_current();
}

static void set_vulkan_ptr(void* ptr) {
    char envval[64];

    int written = snprintf(
            envval,
            sizeof(envval),
            "%" PRIxPTR,
            (uintptr_t) ptr
    );

    if (written < 0 || (size_t) written >= sizeof(envval)) {
        printf("EGLBridge: Failed to format Vulkan pointer\n");
        return;
    }

    if (setenv("VULKAN_PTR", envval, 1) != 0) {
        printf("EGLBridge: Failed to store Vulkan pointer: %s\n",
               strerror(errno));
    }
}

void load_vulkan(void) {
    const char* zinkPreferSystemDriver =
            getenv("POJAV_ZINK_PREFER_SYSTEM_DRIVER");

    int deviceApiLevel = android_get_device_api_level();

    if ((zinkPreferSystemDriver == NULL ||
         strcmp(zinkPreferSystemDriver, "1") != 0) &&
        deviceApiLevel >= 28) {

#ifdef ADRENO_POSSIBLE
        const char* native_dir = getenv("DRIVER_PATH");
        const char* cache_dir = getenv("TMPDIR");

        void* result = loadTurnipVulkan(
                NULL,
                native_dir,
                cache_dir
        );

        if (result != NULL) {
            printf(
                    "AdrenoSupp: Loaded Turnip, loader address: %p\n",
                    result
            );

            set_vulkan_ptr(result);
            return;
        }
#endif
    }

    printf("OSMDroid: Loading Vulkan regularly...\n");

    void* vulkanPtr = dlopen(
            "libvulkan.so",
            RTLD_LAZY | RTLD_LOCAL
    );

    if (vulkanPtr == NULL) {
        const char *error = dlerror();

        printf(
                "OSMDroid: Failed to load Vulkan: %s\n",
                error != NULL ? error : "unknown error"
        );

        set_vulkan_ptr(NULL);
        return;
    }

    printf("OSMDroid: Loaded Vulkan, ptr=%p\n", vulkanPtr);
    set_vulkan_ptr(vulkanPtr);
}

/*
 * Initialize the selected renderer.
 *
 * Return:
 *   0  = success
 *  -1  = initialization failure
 */
int pojavInitOpenGL(void) {
    if (pojav_environ == NULL) {
        printf("EGLBridge: Environment unavailable in OpenGL init\n");
        return -1;
    }

    const char *renderer = get_renderer_name();

    if (strncmp(renderer, "opengles", 8) == 0) {
        pojav_environ->config_renderer = RENDERER_GL4ES;

        if (strcmp(renderer, "opengles3_desktopgl_zink_kopper") == 0) {
            load_vulkan();

            setenv("GALLIUM_DRIVER", "zink", 1);
            setenv("MESA_ANDROID_NO_KMS_SWRAST", "1", 1);
        }

        set_gl_bridge_tbl();

    } else if (strcmp(renderer, "custom_gallium") == 0) {
        pojav_environ->config_renderer = RENDERER_VK_ZINK;

        load_vulkan();
        set_osm_bridge_tbl();

    } else if (strcmp(renderer, "vulkan_zink") == 0) {
        pojav_environ->config_renderer = RENDERER_VK_ZINK;

        load_vulkan();
        setenv("GALLIUM_DRIVER", "zink", 1);
        set_osm_bridge_tbl();

    } else if (strcmp(renderer, "gallium_freedreno") == 0) {
        pojav_environ->config_renderer = RENDERER_VK_ZINK;

        load_vulkan();
        setenv("MESA_LOADER_DRIVER_OVERRIDE", "kgsl", 1);
        setenv("GALLIUM_DRIVER", "freedreno", 1);
        set_osm_bridge_tbl();

    } else if (strcmp(renderer, "gallium_panfrost") == 0) {
        pojav_environ->config_renderer = RENDERER_VK_ZINK;

        setenv("GALLIUM_DRIVER", "panfrost", 1);
        setenv("MESA_DISK_CACHE_SINGLE_FILE", "1", 1);
        set_osm_bridge_tbl();

    } else if (strcmp(renderer, "gallium_virgl") == 0) {
        pojav_environ->config_renderer = RENDERER_VIRGL;

        setenv("GALLIUM_DRIVER", "virpipe", 1);
        setenv("OSMESA_NO_FLUSH_FRONTBUFFER", "1", 0);
        setenv("MESA_GL_VERSION_OVERRIDE", "4.3", 1);
        setenv("MESA_GLSL_VERSION_OVERRIDE", "430", 1);

        if (!virglInit()) {
            printf("EGLBridge: VirGL initialization failed\n");
            return -1;
        }

        printf("EGLBridge: VirGL initialization started\n");
        return 0;

    } else {
        printf("EGLBridge: Unsupported renderer: %s\n", renderer);
        return -1;
    }

    if (br_init == NULL) {
        printf("EGLBridge: Renderer initializer is unavailable\n");
        return -1;
    }

    if (!br_init()) {
        printf("EGLBridge: Renderer initialization failed: %s\n", renderer);
        return -1;
    }

    if (br_setup_window != NULL) {
        br_setup_window();
    }

    return 0;
}

static JNIEnv *get_attached_env_for_renderer(JavaVM *jvm) {
    if (jvm == NULL) {
        printf("get_attached_env: JavaVM is NULL\n");
        return NULL;
    }

    JNIEnv *jvm_env = NULL;

    jint env_result = (*jvm)->GetEnv(
            jvm,
            (void **) &jvm_env,
            JNI_VERSION_1_4
    );

    if (env_result == JNI_EDETACHED) {
        env_result = (*jvm)->AttachCurrentThread(
                jvm,
                &jvm_env,
                NULL
        );
    }

    if (env_result != JNI_OK || jvm_env == NULL) {
        printf("get_attached_env failed: %i\n", env_result);
        return NULL;
    }

    return jvm_env;
}

EXTERNAL_API int pojavInit(void) {
    if (pojav_environ == NULL) {
        printf("pojavInit: Environment is NULL\n");
        return 0;
    }

    if (pojav_environ->runtimeJavaVMPtr == NULL) {
        printf("pojavInit: JavaVM is NULL\n");
        return 0;
    }

    if (pojav_environ->pojavWindow == NULL) {
        printf("pojavInit: Native window is NULL\n");
        return 0;
    }

    pojav_environ->glfwThreadVmEnv =
            get_attached_env_for_renderer(
                    pojav_environ->runtimeJavaVMPtr
            );

    if (pojav_environ->glfwThreadVmEnv == NULL) {
        printf("Failed to attach Java-side JNIEnv to GLFW thread\n");
        return 0;
    }

    if (!ensureGlfwNativeBridgeInitialized(
            pojav_environ->glfwThreadVmEnv,
            NULL
    )) {
        printf("pojavInit: GLFW bridge is not initialized\n");
        return 0;
    }

    ANativeWindow_acquire(pojav_environ->pojavWindow);

    pojav_environ->savedWidth =
            ANativeWindow_getWidth(pojav_environ->pojavWindow);

    pojav_environ->savedHeight =
            ANativeWindow_getHeight(pojav_environ->pojavWindow);

    if (pojav_environ->savedWidth <= 0 ||
        pojav_environ->savedHeight <= 0) {
        printf("pojavInit: Invalid window dimensions\n");
        ANativeWindow_release(pojav_environ->pojavWindow);
        return 0;
    }

    ANativeWindow_setBuffersGeometry(
            pojav_environ->pojavWindow,
            pojav_environ->savedWidth,
            pojav_environ->savedHeight,
            AHARDWAREBUFFER_FORMAT_R8G8B8X8_UNORM
    );

    updateMonitorSize(
            pojav_environ->savedWidth,
            pojav_environ->savedHeight
    );

    int rendererResult = pojavInitOpenGL();

    if (rendererResult != 0) {
        printf(
                "pojavInit: Renderer initialization failed (renderer=%d)\n",
                pojav_environ->config_renderer
        );

        ANativeWindow_release(pojav_environ->pojavWindow);
        return 0;
    }

    if (pojav_environ->config_renderer != RENDERER_VULKAN &&
        getenv("POJAV_VSYNC_IN_ZINK") == NULL) {
        setNativeWindowSwapInterval(
                pojav_environ->pojavWindow,
                0
        );
    }

    return 1;
}

EXTERNAL_API void pojavSetWindowHint(int hint, int value) {
    if (pojav_environ == NULL) {
        return;
    }

    if (hint != GLFW_CLIENT_API) {
        return;
    }

    switch (value) {
        case GLFW_NO_API:
            pojav_environ->config_renderer = RENDERER_VULKAN;
            break;

        case GLFW_OPENGL_API: {
            const char *renderer = get_renderer_name();

            if (strncmp(renderer, "opengles", 8) == 0) {
                pojav_environ->config_renderer = RENDERER_GL4ES;
            } else if (strcmp(renderer, "vulkan_zink") == 0) {
                pojav_environ->config_renderer = RENDERER_VK_ZINK;
            }

            break;
        }

        default:
            printf("GLFW: Unimplemented API 0x%x\n", value);
            abort();
    }
}

EXTERNAL_API void pojavSwapBuffers(void) {
    calculateFPS();

    if (pojav_environ == NULL) {
        return;
    }

    if (pojav_environ->config_renderer == RENDERER_VK_ZINK ||
        pojav_environ->config_renderer == RENDERER_GL4ES) {
        if (br_swap_buffers != NULL) {
            br_swap_buffers();
        }
    }

    if (pojav_environ->config_renderer == RENDERER_VIRGL) {
        virglSwapBuffers();
    }
}

EXTERNAL_API void pojavMakeCurrent(void* window) {
    if (pojav_environ == NULL) {
        return;
    }

    if (pojav_environ->config_renderer == RENDERER_VK_ZINK ||
        pojav_environ->config_renderer == RENDERER_GL4ES) {
        if (br_make_current != NULL) {
            br_make_current((basic_render_window_t*) window);
        }
    }

    if (pojav_environ->config_renderer == RENDERER_VIRGL) {
        virglMakeCurrent(window);
    }
}

EXTERNAL_API void* pojavCreateContext(void* contextSrc) {
    if (pojav_environ == NULL) {
        return NULL;
    }

    if (pojav_environ->config_renderer == RENDERER_VULKAN) {
        return (void *) pojav_environ->pojavWindow;
    }

    if (pojav_environ->config_renderer == RENDERER_VIRGL) {
        return virglCreateContext(contextSrc);
    }

    if (br_init_context == NULL) {
        printf("EGLBridge: Context initializer unavailable\n");
        return NULL;
    }

    return br_init_context((basic_render_window_t*) contextSrc);
}

void* maybe_load_vulkan(void) {
    const char *vulkanPtr = getenv("VULKAN_PTR");

    if (vulkanPtr == NULL || vulkanPtr[0] == '\0') {
        load_vulkan();
        vulkanPtr = getenv("VULKAN_PTR");
    }

    if (vulkanPtr == NULL || vulkanPtr[0] == '\0') {
        printf("EGLBridge: Vulkan pointer is unavailable\n");
        return NULL;
    }

    errno = 0;

    char *end = NULL;
    unsigned long long pointerValue =
            strtoull(vulkanPtr, &end, 16);

    if (errno != 0 ||
        end == vulkanPtr ||
        end == NULL ||
        *end != '\0' ||
        pointerValue == 0) {
        printf("EGLBridge: Invalid Vulkan pointer value\n");
        return NULL;
    }

    return (void *) (uintptr_t) pointerValue;
}

static int frameCount = 0;
static int fps = 0;
static time_t lastTime = 0;

void calculateFPS(void) {
    frameCount++;

    time_t currentTime = time(NULL);

    if (currentTime != lastTime) {
        lastTime = currentTime;
        fps = frameCount;
        frameCount = 0;
    }

    if (pojav_environ == NULL) {
        return;
    }

    if (!pojav_environ->hasGraphicOutput &&
        pojav_environ->dalvikJavaVMPtr != NULL &&
        pojav_environ->bridgeClazz != NULL &&
        pojav_environ->method_onGraphicOutput != NULL) {

        JavaVM *dalvikVm = pojav_environ->dalvikJavaVMPtr;
        JNIEnv *dalvikEnv = NULL;

        jint getEnvResult = (*dalvikVm)->GetEnv(
                dalvikVm,
                (void **) &dalvikEnv,
                JNI_VERSION_1_4
        );

        bool detachedBefore = (getEnvResult == JNI_EDETACHED);

        if (detachedBefore) {
            jint attachResult = (*dalvikVm)->AttachCurrentThread(
                    dalvikVm,
                    &dalvikEnv,
                    NULL
            );

            if (attachResult != JNI_OK) {
                printf(
                        "calculateFPS: AttachCurrentThread failed: %d\n",
                        attachResult
                );
                return;
            }
        } else if (getEnvResult != JNI_OK) {
            printf(
                    "calculateFPS: GetEnv failed: %d\n",
                    getEnvResult
            );
            return;
        }

        if (dalvikEnv != NULL) {
            (*dalvikEnv)->CallStaticVoidMethod(
                    dalvikEnv,
                    pojav_environ->bridgeClazz,
                    pojav_environ->method_onGraphicOutput
            );

            if ((*dalvikEnv)->ExceptionCheck(dalvikEnv)) {
                printf("calculateFPS: Java callback raised an exception\n");
            }

            if (detachedBefore) {
                (*dalvikVm)->DetachCurrentThread(dalvikVm);
            }

            pojav_environ->hasGraphicOutput = true;
        }
    }
}

EXTERNAL_API JNIEXPORT void JNICALL
Java_org_lwjgl_vulkan_VK_updateFps(
        ABI_COMPAT JNIEnv *env,
        ABI_COMPAT jclass thiz
) {
    calculateFPS();
}

EXTERNAL_API JNIEXPORT jint JNICALL
Java_org_lwjgl_glfw_CallbackBridge_getCurrentFps(
        ABI_COMPAT JNIEnv *env,
        ABI_COMPAT jclass clazz
) {
    return fps;
}

EXTERNAL_API JNIEXPORT jlong JNICALL
Java_org_lwjgl_vulkan_VK_getVulkanDriverHandle(
        ABI_COMPAT JNIEnv *env,
        ABI_COMPAT jclass thiz
) {
    printf("EGLBridge: LWJGL-side Vulkan loader requested the Vulkan handle\n");
    return (jlong) (uintptr_t) maybe_load_vulkan();
}

EXTERNAL_API void pojavSwapInterval(int interval) {
    if (pojav_environ == NULL) {
        return;
    }

    lastSwapInterval = interval;

    if (pojav_environ->config_renderer == RENDERER_VK_ZINK ||
        pojav_environ->config_renderer == RENDERER_GL4ES) {
        if (br_swap_interval != NULL) {
            br_swap_interval(interval);
        }
    }

    if (pojav_environ->config_renderer == RENDERER_VIRGL) {
        virglSwapInterval(interval);
    }
}
