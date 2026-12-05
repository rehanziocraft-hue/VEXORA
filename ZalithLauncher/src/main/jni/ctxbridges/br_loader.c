
//
// Created by Vera-Firefly on 28.01.2025.
//
#include <string.h>
#include <stdio.h>
#include <dlfcn.h>

#include "br_loader.h"
#include "egl_loader.h"
#include "osmesa_loader.h"

__eglMustCastToProperFunctionPointerType (*eglGetProcAddress_p)(const char *procname);
void* (*OSMesaGetProcAddress_p)(const char* funcName);

void* load_symbol(void* handle, const char* symbol_name) {
    if (handle == NULL || symbol_name == NULL) {
        return NULL;
    }

    dlerror();

    void* symbol = dlsym(handle, symbol_name);
    const char* error = dlerror();

    if (error != NULL) {
        fprintf(
            stderr,
            "Error[Load Symbol]: Failed to load '%s': %s\n",
            symbol_name,
            error
        );
        return NULL;
    }

    return symbol;
}

void* OSMGetProcAddress(void* handle, const char* symbol_name) {
    if (handle == NULL || symbol_name == NULL) {
        return NULL;
    }

    OSMesaGetProcAddress_p =
        (void* (*)(const char*)) load_symbol(
            handle,
            "OSMesaGetProcAddress"
        );

    if (OSMesaGetProcAddress_p != NULL) {
        void* symbol = OSMesaGetProcAddress_p(symbol_name);

        if (symbol != NULL) {
            return symbol;
        }
    }

    return load_symbol(handle, symbol_name);
}

void* GLGetProcAddress(void* handle, const char* symbol_name) {
    if (handle == NULL || symbol_name == NULL) {
        return NULL;
    }

    eglGetProcAddress_p =
        (__eglMustCastToProperFunctionPointerType (*)(
            const char*
        )) load_symbol(handle, "eglGetProcAddress");

    if (eglGetProcAddress_p != NULL) {
        __eglMustCastToProperFunctionPointerType symbol =
            eglGetProcAddress_p(symbol_name);

        if (symbol != NULL) {
            return (void*) symbol;
        }
    }

    return load_symbol(handle, symbol_name);
}
