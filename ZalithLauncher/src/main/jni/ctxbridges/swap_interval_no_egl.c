
//
// Created by maks on 08.11.2023.
//

#include <stdlib.h>
#include <stdint.h>
#include <string.h>
#include <android/log.h>
#include <android/native_window.h>

// Taken from Android native base definition.
typedef struct android_native_base_t {
    int magic;
    int version;
    void* reserved[4];

    void (*incRef)(struct android_native_base_t* base);
    void (*decRef)(struct android_native_base_t* base);
} android_native_base_t;

#define ANDROID_NATIVE_MAKE_CONSTANT(a,b,c,d) \
    (((unsigned)(a) << 24) | \
     ((unsigned)(b) << 16) | \
     ((unsigned)(c) << 8)  | \
     (unsigned)(d))

#define ANDROID_NATIVE_WINDOW_MAGIC \
    ANDROID_NATIVE_MAKE_CONSTANT('_', 'w', 'n', 'd')

struct ANativeWindowBuffer;

struct ANativeWindow_real {
    struct android_native_base_t common;

    const uint32_t flags;
    const int minSwapInterval;
    const int maxSwapInterval;

    const float xdpi;
    const float ydpi;

    intptr_t oem[4];

    int (*setSwapInterval)(
        struct ANativeWindow* window,
        int interval
    );

    int (*dequeueBuffer_DEPRECATED)(
        struct ANativeWindow* window,
        struct ANativeWindowBuffer** buffer
    );

    int (*lockBuffer_DEPRECATED)(
        struct ANativeWindow* window,
        struct ANativeWindowBuffer* buffer
    );

    int (*queueBuffer_DEPRECATED)(
        struct ANativeWindow* window,
        struct ANativeWindowBuffer* buffer
    );

    int (*query)(
        const struct ANativeWindow* window,
        int what,
        int* value
    );

    int (*perform)(
        struct ANativeWindow* window,
        int operation,
        ...
    );

    int (*cancelBuffer_DEPRECATED)(
        struct ANativeWindow* window,
        struct ANativeWindowBuffer* buffer
    );

    int (*dequeueBuffer)(
        struct ANativeWindow* window,
        struct ANativeWindowBuffer** buffer,
        int* fenceFd
    );

    int (*queueBuffer)(
        struct ANativeWindow* window,
        struct ANativeWindowBuffer* buffer,
        int fenceFd
    );

    int (*cancelBuffer)(
        struct ANativeWindow* window,
        struct ANativeWindowBuffer* buffer,
        int fenceFd
    );
};

void setNativeWindowSwapInterval(
    struct ANativeWindow* nativeWindow,
    int swapInterval
) {
    if (nativeWindow == NULL) {
        __android_log_print(
            ANDROID_LOG_WARN,
            "SwapIntervalNoEGL",
            "ANativeWindow is NULL"
        );
        return;
    }

    if (getenv("POJAV_VSYNC_IN_ZINK") == NULL) {
        swapInterval = 0;
    }

    struct ANativeWindow_real* nativeWindowReal =
        (struct ANativeWindow_real*) nativeWindow;

    if (nativeWindowReal->common.magic !=
        ANDROID_NATIVE_WINDOW_MAGIC) {
        __android_log_print(
            ANDROID_LOG_WARN,
            "SwapIntervalNoEGL",
            "ANativeWindow magic does not match"
        );
        return;
    }

    if (nativeWindowReal->common.version !=
        (int) sizeof(android_native_base_t)) {
        __android_log_print(
            ANDROID_LOG_WARN,
            "SwapIntervalNoEGL",
            "ANativeWindow base version does not match"
        );
        return;
    }

    if (nativeWindowReal->setSwapInterval == NULL) {
        __android_log_print(
            ANDROID_LOG_WARN,
            "SwapIntervalNoEGL",
            "setSwapInterval callback is NULL"
        );
        return;
    }

    int error = nativeWindowReal->setSwapInterval(
        nativeWindow,
        swapInterval
    );

    if (error != 0) {
        __android_log_print(
            ANDROID_LOG_WARN,
            "SwapIntervalNoEGL",
            "Failed to set swap interval: %s",
            strerror(-error)
        );
    }
}
