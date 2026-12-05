
//
// Created by maks on 24.09.2022.
//

#include <android/log.h>
#include <errno.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "environ/environ.h"

#define ENV_TAG "Environ"

struct pojav_environ_s *pojav_environ;

static struct pojav_environ_s *create_environ(void) {
    struct pojav_environ_s *env =
        calloc(1, sizeof(struct pojav_environ_s));

    if (env == NULL) {
        __android_log_print(
            ANDROID_LOG_ERROR,
            ENV_TAG,
            "Failed to allocate environ structure"
        );
        return NULL;
    }

    atomic_init(&env->eventCounter, 0);

    char pointer_text[2 + sizeof(uintptr_t) * 2 + 1];

    int length = snprintf(
        pointer_text,
        sizeof(pointer_text),
        "%p",
        (void *) env
    );

    if (length < 0 || (size_t) length >= sizeof(pointer_text)) {
        __android_log_print(
            ANDROID_LOG_ERROR,
            ENV_TAG,
            "Failed to format environ pointer"
        );
        free(env);
        return NULL;
    }

    if (setenv("POJAV_ENVIRON", pointer_text, 1) != 0) {
        __android_log_print(
            ANDROID_LOG_ERROR,
            ENV_TAG,
            "Failed to set POJAV_ENVIRON: %s",
            strerror(errno)
        );
    }

    return env;
}

__attribute__((constructor))
void env_init(void) {
    const char *env_value = getenv("POJAV_ENVIRON");

    if (env_value != NULL && env_value[0] != '\0') {
        char *endptr = NULL;

        errno = 0;

        unsigned long long parsed_value =
            strtoull(env_value, &endptr, 0);

        if (
            errno == 0 &&
            endptr != env_value &&
            endptr != NULL &&
            *endptr == '\0' &&
            parsed_value != 0 &&
            parsed_value <= (unsigned long long) UINTPTR_MAX
        ) {
            pojav_environ =
                (struct pojav_environ_s *)
                (uintptr_t) parsed_value;

            __android_log_print(
                ANDROID_LOG_INFO,
                ENV_TAG,
                "Found existing environ: %p",
                (void *) pojav_environ
            );

            return;
        }

        __android_log_print(
            ANDROID_LOG_WARN,
            ENV_TAG,
            "Invalid POJAV_ENVIRON value; creating new structure"
        );
    } else {
        __android_log_print(
            ANDROID_LOG_INFO,
            ENV_TAG,
            "No environ found; creating..."
        );
    }

    pojav_environ = create_environ();

    __android_log_print(
        pojav_environ != NULL
            ? ANDROID_LOG_INFO
            : ANDROID_LOG_ERROR,
        ENV_TAG,
        "Environ pointer: %p",
        (void *) pojav_environ
    );
}
