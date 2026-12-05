
/*
 * Copyright (c) 2013, Oracle and/or its affiliates. All rights reserved.
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS FILE HEADER.
 *
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License version 2 only, as
 * published by the Free Software Foundation. Oracle designates this
 * particular file as subject to the "Classpath" exception as provided
 * by Oracle in the LICENSE file that accompanied this code.
 *
 * This code is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License
 * version 2 for more details.
 */

#include <android/log.h>
#include <dlfcn.h>
#include <errno.h>
#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <pthread.h>
#include <unistd.h>
#include <string.h>
#include <signal.h>

#include "logger/logger.h"
#include "utils.h"
#include "environ/environ.h"

#define FULL_VERSION "1.8.0-internal"
#define DOT_VERSION "1.8"

static const char* const_progname = "java";
static const char* const_launcher = "openjdk";
static const char** const_jargs = NULL;
static const char** const_appclasspath = NULL;
static const jboolean const_javaw = JNI_FALSE;
static const jboolean const_cpwildcard = JNI_TRUE;
static const jint const_ergo_class = 0;

typedef jint JLI_Launch_func(
    int argc,
    char **argv,
    int jargc,
    const char** jargv,
    int appclassc,
    const char** appclassv,
    const char* fullversion,
    const char* dotversion,
    const char* pname,
    const char* lname,
    jboolean javaargs,
    jboolean cpwildcard,
    jboolean javaw,
    jint ergo
);

static struct {
    sigset_t tracked_sigset;
    int pipe[2];
    bool initialized;
} abort_waiter_data = {
    .pipe = {-1, -1},
    .initialized = false
};

_Noreturn extern void nominal_exit(int code, bool is_signal);

_Noreturn static void* abort_waiter_thread(void* extraArg) {
    (void) extraArg;

    pthread_sigmask(
        SIG_BLOCK,
        &abort_waiter_data.tracked_sigset,
        NULL
    );

    int signal_number = 0;
    ssize_t bytes_read;

    do {
        bytes_read = read(
            abort_waiter_data.pipe[0],
            &signal_number,
            sizeof(signal_number)
        );
    } while (bytes_read < 0 && errno == EINTR);

    if (bytes_read == sizeof(signal_number)) {
        nominal_exit(signal_number, true);
    }

    nominal_exit(EXIT_FAILURE, false);
}

_Noreturn static void abort_waiter_handler(int signal_number) {
    int saved_errno = errno;

    ssize_t result = write(
        abort_waiter_data.pipe[1],
        &signal_number,
        sizeof(signal_number)
    );

    (void) result;
    errno = saved_errno;

    for (;;) {
        pause();
    }
}

static void abort_waiter_setup(void) {
    const static int tracked_signals[] = {SIGABRT};
    const static size_t ntracked =
        sizeof(tracked_signals) / sizeof(tracked_signals[0]);

    struct sigaction action;

    if (abort_waiter_data.initialized) {
        return;
    }

    sigemptyset(&abort_waiter_data.tracked_sigset);

    for (size_t i = 0; i < ntracked; i++) {
        sigaddset(
            &abort_waiter_data.tracked_sigset,
            tracked_signals[i]
        );
    }

    if (pipe(abort_waiter_data.pipe) != 0) {
        printf(
            "Failed to set up aborter pipe: %s\n",
            strerror(errno)
        );
        return;
    }

    pthread_t waiter_thread;

    int result = pthread_create(
        &waiter_thread,
        NULL,
        abort_waiter_thread,
        NULL
    );

    if (result != 0) {
        printf(
            "Failed to start waiter thread: %s\n",
            strerror(result)
        );

        close(abort_waiter_data.pipe[0]);
        close(abort_waiter_data.pipe[1]);

        abort_waiter_data.pipe[0] = -1;
        abort_waiter_data.pipe[1] = -1;

        return;
    }

    pthread_detach(waiter_thread);

    memset(&action, 0, sizeof(action));
    sigemptyset(&action.sa_mask);

    action.sa_handler = abort_waiter_handler;
    action.sa_flags = 0;

    for (size_t i = 0; i < ntracked; i++) {
        if (sigaction(
            tracked_signals[i],
            &action,
            NULL
        ) != 0) {
            printf(
                "Failed to set signal handler: %s\n",
                strerror(errno)
            );
        }
    }

    abort_waiter_data.initialized = true;
}

static jint launchJVM(int margc, char** margv) {
    void* libjli = dlopen(
        "libjli.so",
        RTLD_LAZY | RTLD_GLOBAL
    );

    struct sigaction clean_sa;

    memset(&clean_sa, 0, sizeof(clean_sa));
    sigemptyset(&clean_sa.sa_mask);
    clean_sa.sa_flags = 0;

    for (int sigid = SIGHUP; sigid < NSIG; sigid++) {
        if (sigid == SIGSEGV) {
            clean_sa.sa_handler = SIG_IGN;
        } else {
            clean_sa.sa_handler = SIG_DFL;
        }

        sigaction(sigid, &clean_sa, NULL);
    }

    abort_waiter_setup();

    if (libjli == NULL) {
        LOG_TO_E("JLI lib = NULL: %s", dlerror());
        return -1;
    }

    LOG_TO_D("Found JLI lib");

    JLI_Launch_func *pJLI_Launch =
        (JLI_Launch_func *) dlsym(libjli, "JLI_Launch");

    if (pJLI_Launch == NULL) {
        LOG_TO_E("JLI_Launch = NULL: %s", dlerror());
        dlclose(libjli);
        return -1;
    }

    LOG_TO_D("Calling JLI_Launch");

    jint result = pJLI_Launch(
        margc,
        margv,
        0,
        NULL,
        0,
        NULL,
        FULL_VERSION,
        DOT_VERSION,
        *margv,
        *margv,
        (const_jargs != NULL) ? JNI_TRUE : JNI_FALSE,
        const_cpwildcard,
        const_javaw,
        const_ergo_class
    );

    dlclose(libjli);

    return result;
}

JNIEXPORT jint JNICALL
Java_com_oracle_dalvik_VMLauncher_launchJVM(
    JNIEnv *env,
    jclass clazz,
    jobjectArray argsArray
) {
    (void) clazz;

    if (env == NULL || pojav_environ == NULL) {
        LOG_TO_E("Invalid JNI environment");
        return -1;
    }

    pojav_environ->dalvikJNIEnvPtr_ANDROID = env;

    if (argsArray == NULL) {
        LOG_TO_E("Args array null, returning");
        return -1;
    }

    jint argc = (*env)->GetArrayLength(env, argsArray);

    if ((*env)->ExceptionCheck(env)) {
        LOG_TO_E("Failed to read JVM argument count");
        return -1;
    }

    char **argv = convert_to_char_array(env, argsArray);

    if (argv == NULL) {
        LOG_TO_E("Failed to convert JVM arguments");
        return -1;
    }

    LOG_TO_D("Done processing args");

    jint result = launchJVM(argc, argv);

    LOG_TO_D("Going to free args");

    free_char_array(env, argsArray, argv);

    LOG_TO_D("Free done");

    return result;
}
