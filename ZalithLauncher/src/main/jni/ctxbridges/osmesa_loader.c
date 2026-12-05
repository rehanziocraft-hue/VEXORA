
#include <stdio.h>
#include <stdlib.h>
#include <stdbool.h>
#include <stdint.h>
#include <dlfcn.h>
#include <string.h>

#include "environ/environ.h"
#include "br_loader.h"
#include "osmesa_loader.h"
#include "renderer_config.h"

GLboolean (*OSMesaMakeCurrent_p)(OSMesaContext, void*, GLenum, GLsizei, GLsizei);
OSMesaContext (*OSMesaGetCurrentContext_p)(void);
OSMesaContext (*OSMesaCreateContext_p)(GLenum, OSMesaContext);
void (*OSMesaDestroyContext_p)(OSMesaContext);
void (*OSMesaFlushFrontbuffer_p)(void);
void (*OSMesaPixelStore_p)(GLint, GLint);
GLubyte* (*glGetString_p)(GLenum);
void (*glFinish_p)(void);
void (*glClearColor_p)(GLclampf, GLclampf, GLclampf, GLclampf);
void (*glClear_p)(GLbitfield);
void (*glReadPixels_p)(GLint, GLint, GLsizei, GLsizei, GLenum, GLenum, void*);
void (*glReadBuffer_p)(GLenum);

static void* osmesa_handle = NULL;

static void clear_osmesa_symbols(void) {
    OSMesaMakeCurrent_p = NULL;
    OSMesaGetCurrentContext_p = NULL;
    OSMesaCreateContext_p = NULL;
    OSMesaDestroyContext_p = NULL;
    OSMesaFlushFrontbuffer_p = NULL;
    OSMesaPixelStore_p = NULL;
    glGetString_p = NULL;
    glFinish_p = NULL;
    glClearColor_p = NULL;
    glClear_p = NULL;
    glReadPixels_p = NULL;
    glReadBuffer_p = NULL;
}

bool is_renderer_vulkan(void) {
    if (pojav_environ == NULL) {
        return false;
    }

    return pojav_environ->config_renderer == RENDERER_VK_ZINK ||
           pojav_environ->config_renderer == RENDERER_VIRGL;
}

static char* construct_main_path(
    const char* mesa_name,
    const char* native_dir
) {
    if (mesa_name == NULL || mesa_name[0] == '\0') {
        return NULL;
    }

    if (strncmp(mesa_name, "/data", 5) == 0) {
        return strdup(mesa_name);
    }

    if (native_dir == NULL || native_dir[0] == '\0') {
        return NULL;
    }

    char* path = NULL;

    if (asprintf(&path, "%s/%s", native_dir, mesa_name) < 0) {
        free(path);
        return NULL;
    }

    return path;
}

void dlsym_OSMesa(void) {
    if (!is_renderer_vulkan()) {
        return;
    }

    if (osmesa_handle != NULL) {
        return;
    }

    clear_osmesa_symbols();

    const char* mesa_name = getenv("LIB_MESA_NAME");
    const char* native_dir = getenv("POJAV_NATIVEDIR");

    char* main_path = construct_main_path(mesa_name, native_dir);

    if (main_path == NULL) {
        fprintf(stderr, "OSMesa: invalid library path environment.\n");
        return;
    }

    void* handle = dlopen(main_path, RTLD_LOCAL | RTLD_LAZY);
    free(main_path);

    if (handle == NULL) {
        const char* error = dlerror();
        fprintf(stderr, "OSMesa: dlopen failed: %s\n",
                error != NULL ? error : "unknown error");
        return;
    }

    OSMesaMakeCurrent_p = OSMGetProcAddress(handle, "OSMesaMakeCurrent");
    OSMesaGetCurrentContext_p = OSMGetProcAddress(handle, "OSMesaGetCurrentContext");
    OSMesaCreateContext_p = OSMGetProcAddress(handle, "OSMesaCreateContext");
    OSMesaDestroyContext_p = OSMGetProcAddress(handle, "OSMesaDestroyContext");
    OSMesaFlushFrontbuffer_p = OSMGetProcAddress(handle, "OSMesaFlushFrontbuffer");
    OSMesaPixelStore_p = OSMGetProcAddress(handle, "OSMesaPixelStore");
    glGetString_p = OSMGetProcAddress(handle, "glGetString");
    glClearColor_p = OSMGetProcAddress(handle, "glClearColor");
    glClear_p = OSMGetProcAddress(handle, "glClear");
    glFinish_p = OSMGetProcAddress(handle, "glFinish");
    glReadPixels_p = OSMGetProcAddress(handle, "glReadPixels");
    glReadBuffer_p = OSMGetProcAddress(handle, "glReadBuffer");

    if (OSMesaMakeCurrent_p == NULL ||
        OSMesaGetCurrentContext_p == NULL ||
        OSMesaCreateContext_p == NULL ||
        OSMesaDestroyContext_p == NULL ||
        OSMesaPixelStore_p == NULL ||
        glGetString_p == NULL ||
        glClearColor_p == NULL ||
        glClear_p == NULL ||
        glFinish_p == NULL ||
        glReadPixels_p == NULL ||
        glReadBuffer_p == NULL) {

        fprintf(stderr, "OSMesa: required symbols are missing.\n");
        clear_osmesa_symbols();
        dlclose(handle);
        return;
    }

    osmesa_handle = handle;
}
