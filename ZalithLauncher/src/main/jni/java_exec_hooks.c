
//
// VEXORA Launcher
// Based on upstream PojavLauncher code.
// Preserve upstream license and copyright notices.
//

#include <jni.h>
#include <string.h>
#include <stdlib.h>
#include <stdio.h>
#include <limits.h>
#include <stdint.h>
#include <dlfcn.h>
#include <libgen.h>

#include <environ/environ.h>
#include <android/log.h>
#include <utils.h>

static jint (*orig_ProcessImpl_forkAndExec)(
    JNIEnv *env,
    jobject process,
    jint mode,
    jbyteArray helperpath,
    jbyteArray prog,
    jbyteArray argBlock,
    jint argc,
    jbyteArray envBlock,
    jint envc,
    jbyteArray dir,
    jintArray std_fds,
    jboolean redirectErrorStream
);

static jbyteArray stringToBytes(JNIEnv *env, const char *string) {
    if (env == NULL || string == NULL) {
        return NULL;
    }

    size_t length = strlen(string);

    if (length >= (size_t) INT_MAX) {
        return NULL;
    }

    jsize arrayLength = (jsize)(length + 1);
    jbyteArray result = (*env)->NewByteArray(env, arrayLength);

    if (result == NULL) {
        return NULL;
    }

    (*env)->SetByteArrayRegion(
        env,
        result,
        0,
        arrayLength,
        (const jbyte *)string
    );

    if ((*env)->ExceptionCheck(env)) {
        (*env)->DeleteLocalRef(env, result);
        return NULL;
    }

    return result;
}

/*
 * Build a safe environment block:
 *
 * LD_LIBRARY_PATH=<directory>\0
 * PATH=<directory>\0
 */
static bool replaceLibPathInEnvBlock(
    JNIEnv *env,
    jbyteArray *envBlock,
    jint *envc,
    const char *directory
) {
    static bool warningShown = false;

    if (env == NULL || envBlock == NULL ||
        envc == NULL || directory == NULL) {
        return false;
    }

    if (*envBlock != NULL && !warningShown) {
        printf(
            "VEXORA WARN: Original environment variables "
            "are not preserved by this replacement.\n"
        );
        warningShown = true;
    }

    const char prefix1[] = "LD_LIBRARY_PATH=";
    const char prefix2[] = "PATH=";

    size_t directoryLength = strlen(directory);
    size_t prefix1Length = sizeof(prefix1) - 1;
    size_t prefix2Length = sizeof(prefix2) - 1;

    size_t maxLength = (size_t)INT_MAX;

    if (directoryLength > maxLength - prefix1Length - prefix2Length - 2) {
        return false;
    }

    size_t totalLength =
        prefix1Length + directoryLength + 1 +
        prefix2Length + directoryLength + 1;

    char *buffer = (char *)malloc(totalLength);

    if (buffer == NULL) {
        return false;
    }

    size_t offset = 0;

    memcpy(buffer + offset, prefix1, prefix1Length);
    offset += prefix1Length;

    memcpy(buffer + offset, directory, directoryLength);
    offset += directoryLength;

    buffer[offset++] = '\0';

    memcpy(buffer + offset, prefix2, prefix2Length);
    offset += prefix2Length;

    memcpy(buffer + offset, directory, directoryLength);
    offset += directoryLength;

    buffer[offset++] = '\0';

    jbyteArray newBlock = (*env)->NewByteArray(
        env,
        (jsize)totalLength
    );

    if (newBlock == NULL) {
        free(buffer);
        return false;
    }

    (*env)->SetByteArrayRegion(
        env,
        newBlock,
        0,
        (jsize)totalLength,
        (const jbyte *)buffer
    );

    free(buffer);

    if ((*env)->ExceptionCheck(env)) {
        (*env)->DeleteLocalRef(env, newBlock);
        return false;
    }

    *envBlock = newBlock;
    *envc = 2;

    return true;
}

static jint hooked_ProcessImpl_forkAndExec(
    JNIEnv *env,
    jobject process,
    jint mode,
    jbyteArray helperpath,
    jbyteArray prog,
    jbyteArray argBlock,
    jint argc,
    jbyteArray envBlock,
    jint envc,
    jbyteArray dir,
    jintArray std_fds,
    jboolean redirectErrorStream
) {
    if (env == NULL || prog == NULL ||
        orig_ProcessImpl_forkAndExec == NULL) {
        return -1;
    }

    jsize progLength = (*env)->GetArrayLength(env, prog);

    if (progLength <= 0) {
        return -1;
    }

    jbyte *progBytes = (*env)->GetByteArrayElements(
        env,
        prog,
        NULL
    );

    if (progBytes == NULL) {
        return -1;
    }

    /*
     * Find the basename while the JNI byte array is still valid.
     * Do not retain pointers after ReleaseByteArrayElements().
     */
    const char *programPath = (const char *)progBytes;

    const char *terminator = (const char *)memchr(
        programPath,
        '\0',
        (size_t)progLength
    );

    size_t pathLength = terminator != NULL
        ? (size_t)(terminator - programPath)
        : (size_t)progLength;

    const char *basenameStart = programPath;

    for (size_t i = 0; i < pathLength; i++) {
        if (programPath[i] == '/') {
            basenameStart = programPath + i + 1;
        }
    }

    size_t basenameLength =
        pathLength - (size_t)(basenameStart - programPath);

    bool isXdgOpen =
        basenameLength == sizeof("xdg-open") - 1 &&
        memcmp(basenameStart, "xdg-open", basenameLength) == 0;

    bool isFfmpeg =
        basenameLength == sizeof("ffmpeg") - 1 &&
        memcmp(basenameStart, "ffmpeg", basenameLength) == 0;

    (*env)->ReleaseByteArrayElements(
        env,
        prog,
        progBytes,
        JNI_ABORT
    );

    if (isXdgOpen) {
        Java_org_lwjgl_glfw_CallbackBridge_nativeClipboard(
            env,
            NULL,
            CLIPBOARD_OPEN,
            argBlock
        );

        return 0;
    }

    if (isFfmpeg) {
        const char *ffmpegPath = getenv("POJAV_FFMPEG_PATH");

        if (ffmpegPath != NULL && ffmpegPath[0] != '\0') {
            char *pathCopy = strdup(ffmpegPath);

            if (pathCopy != NULL) {
                char *directory = dirname(pathCopy);

                jbyteArray replacementProg =
                    stringToBytes(env, ffmpegPath);

                jbyteArray replacementEnv = envBlock;

                jint replacementEnvc = envc;

                bool envSuccess = replaceLibPathInEnvBlock(
                    env,
                    &replacementEnv,
                    &replacementEnvc,
                    directory
                );

                if (replacementProg != NULL && envSuccess) {
                    jint result = orig_ProcessImpl_forkAndExec(
                        env,
                        process,
                        mode,
                        helperpath,
                        replacementProg,
                        argBlock,
                        argc,
                        replacementEnv,
                        replacementEnvc,
                        dir,
                        std_fds,
                        redirectErrorStream
                    );

                    (*env)->DeleteLocalRef(env, replacementProg);
                    (*env)->DeleteLocalRef(env, replacementEnv);

                    free(pathCopy);
                    return result;
                }

                if (replacementProg != NULL) {
                    (*env)->DeleteLocalRef(env, replacementProg);
                }

                if (envSuccess) {
                    (*env)->DeleteLocalRef(env, replacementEnv);
                }

                free(pathCopy);
            }
        }
    }

    return orig_ProcessImpl_forkAndExec(
        env,
        process,
        mode,
        helperpath,
        prog,
        argBlock,
        argc,
        envBlock,
        envc,
        dir,
        std_fds,
        redirectErrorStream
    );
}

void hookExec(void) {
    if (pojav_environ == NULL ||
        pojav_environ->runtimeJNIEnvPtr_JRE == NULL) {
        printf("VEXORA ERROR: Runtime JNI environment unavailable\n");
        return;
    }

    JNIEnv *env = pojav_environ->runtimeJNIEnvPtr_JRE;

    orig_ProcessImpl_forkAndExec = dlsym(
        RTLD_DEFAULT,
        "Java_java_lang_UNIXProcess_forkAndExec"
    );

    const char *className = "java/lang/UNIXProcess";

    if (orig_ProcessImpl_forkAndExec == NULL) {
        orig_ProcessImpl_forkAndExec = dlsym(
            RTLD_DEFAULT,
            "Java_java_lang_ProcessImpl_forkAndExec"
        );

        className = "java/lang/ProcessImpl";
    }

    if (orig_ProcessImpl_forkAndExec == NULL) {
        printf("VEXORA ERROR: forkAndExec symbol not found\n");
        return;
    }

    jclass cls = (*env)->FindClass(env, className);

    if (cls == NULL) {
        printf("VEXORA ERROR: ProcessImpl class not found\n");
        return;
    }

    JNINativeMethod methods[] = {
        {
            "forkAndExec",
            "(I[B[B[BI[BI[B[IZ)I",
            (void *)&hooked_ProcessImpl_forkAndExec
        }
    };

    jint result = (*env)->RegisterNatives(
        env,
        cls,
        methods,
        1
    );

    if (result != JNI_OK) {
        printf("VEXORA ERROR: RegisterNatives failed: %d\n", result);
    } else {
        printf("VEXORA: forkAndExec registered successfully\n");
    }

    (*env)->DeleteLocalRef(env, cls);
}
