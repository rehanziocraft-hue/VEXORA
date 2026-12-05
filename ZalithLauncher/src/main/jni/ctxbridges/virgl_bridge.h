
//
// Created by Vera-Firefly on 20.08.2024.
//

#ifndef VIRGL_BRIDGE_H
#define VIRGL_BRIDGE_H

#include <stdbool.h>

#ifdef __cplusplus
extern "C" {
#endif

bool loadSymbolsVirGL(void);
int virglInit(void);

void* virglCreateContext(void* contextSrc);
void* virglGetCurrentContext(void);

void virglMakeCurrent(void* window);
void virglSwapBuffers(void);
void virglSwapInterval(int interval);

#ifdef __cplusplus
}
#endif

#endif // VIRGL_BRIDGE_H
