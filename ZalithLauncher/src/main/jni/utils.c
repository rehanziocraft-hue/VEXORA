
#include <jni.h>
#include <dlfcn.h>
#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>
#include <stdint.h>
#include <stdbool.h>
#include <string.h>

#include "logger/logger.h"
#include "utils.h"

typedef void (*android_update_LD_LIBRARY_PATH_t)(char *);

long shared_awt_surface = 0;

/*
 * Convert Java String[] into a native char**.
 * Every string is copied into native memory.
 * Release the result with free_char_array().
 */
char **convert_to_char_array(
    JNIEnv *env,
    jobjectArray jstringArray
) {
    if (env == NULL || jstringArray == NULL) {
        return NULL;
    }

    jsize count = (*env)->GetArrayLength(env, jstringArray);

    if ((*env)->ExceptionCheck(env)) {
        return NULL;
    }

    char **array = calloc((size_t) count + 1, sizeof(char *));

    if (array == NULL) {
        return NULL;
    }

    for (jsize i = 0; i < count; i++) {
        jstring row = (jstring) (*env)->GetObjectArrayElement(
            env,
            jstringArray,
            i
        );

        if (row == NULL || (*env)->ExceptionCheck(env)) {
            if (row != NULL) {
                (*env)->DeleteLocalRef(env, row);
            }

            free_char_array(env, jstringArray, (const char **) array);
            return NULL;
        }

        jsize length = (*env)->GetStringUTFLength(env, row);

        if ((*env)->ExceptionCheck(env)) {
            (*env)->DeleteLocalRef(env, row);
            free_char_array(env, jstringArray, (const char **) array);
            return NULL;
        }

        const char *utf = (*env)->GetStringUTFChars(
            env,
            row,
            NULL
        );

        if (utf == NULL || (*env)->ExceptionCheck(env)) {
            if (utf != NULL) {
                (*env)->ReleaseStringUTFChars(env, row, utf);
            }

            (*env)->DeleteLocalRef(env, row);
            free_char_array(env, jstringArray, (const char **) array);
            return NULL;
        }

        array[i] = malloc((size_t) length + 1);

        if (array[i] == NULL) {
            (*env)->ReleaseStringUTFChars(env, row, utf);
            (*env)->DeleteLocalRef(env, row);
            free_char_array(env, jstringArray, (const char **) array);
            return NULL;
        }

        memcpy(array[i], utf, (size_t) length);
        array[i][length] = '\0';

        (*env)->ReleaseStringUTFChars(env, row, utf);
        (*env)->DeleteLocalRef(env, row);

        if ((*env)->ExceptionCheck(env)) {
            free_char_array(env, jstringArray, (const char **) array);
            return NULL;
        }
    }

    return array;
}

/*
 * Convert native char** into Java String[].
 */
jobjectArray convert_from_char_array(
    JNIEnv *env,
    char **charArray,
    int num_rows
) {
    if (env == NULL || num_rows < 0) {
        return NULL;
    }

    if (num_rows > 0 && charArray == NULL) {
        return NULL;
    }

    jclass stringClass = (*env)->FindClass(
        env,
        "java/lang/String"
    );

    if (stringClass == NULL || (*env)->ExceptionCheck(env)) {
        return NULL;
    }

    jobjectArray result = (*env)->NewObjectArray(
        env,
        num_rows,
        stringClass,
        NULL
    );

    (*env)->DeleteLocalRef(env, stringClass);

    if (result == NULL || (*env)->ExceptionCheck(env)) {
        return NULL;
    }

    for (int i = 0; i < num_rows; i++) {
        if (charArray[i] == NULL) {
            continue;
        }

        jstring value = (*env)->NewStringUTF(
            env,
            charArray[i]
        );

        if (value == NULL || (*env)->ExceptionCheck(env)) {
            if (value != NULL) {
                (*env)->DeleteLocalRef(env, value);
            }

            (*env)->DeleteLocalRef(env, result);
            return NULL;
        }

        (*env)->SetObjectArrayElement(
            env,
            result,
            i,
            value
        );

        (*env)->DeleteLocalRef(env, value);

        if ((*env)->ExceptionCheck(env)) {
            (*env)->DeleteLocalRef(env, result);
            return NULL;
        }
    }

    return result;
}

/*
 * Release native memory allocated by convert_to_char_array().
 *
 * env and jstringArray are retained in the function signature
 * for compatibility with existing callers.
 */
void free_char_array(
    JNIEnv *env,
    jobjectArray jstringArray,
    const char **charArray
) {
    (void) env;
    (void) jstringArray;

    if (charArray == NULL) {
        return;
    }

    char **array = (char **) charArray;

    for (size_t i = 0; array[i] != NULL; i++) {
        free(array[i]);
    }

    free(array);
}

/*
 * Copy a Java String between JNI environments.
 */
jstring convertStringJVM(
    JNIEnv *srcEnv,
    JNIEnv *dstEnv,
    jstring srcStr
) {
    if (srcEnv == NULL || dstEnv == NULL || srcStr == NULL) {
        return NULL;
    }

    const char *src = (*srcEnv)->GetStringUTFChars(
        srcEnv,
        srcStr,
        NULL
    );

    if (src == NULL || (*srcEnv)->ExceptionCheck(srcEnv)) {
        return NULL;
    }

    jstring result = (*dstEnv)->NewStringUTF(
        dstEnv,
        src
    );

    (*srcEnv)->ReleaseStringUTFChars(
        srcEnv,
        srcStr,
        src
    );

    if ((*dstEnv)->ExceptionCheck(dstEnv)) {
        return NULL;
    }

    return result;
}

/*
 * Return the AWT bridge surface.
 */
JNIEXPORT jlong JNICALL
Java_android_view_Surface_nativeGetBridgeSurfaceAWT(
    JNIEnv *env,
    jclass clazz
) {
    (void) env;
    (void) clazz;

    return (jlong) shared_awt_surface;
}

/*
 * Register native methods from a dynamically loaded symbol.
 */
JNIEXPORT jint JNICALL
Java_android_os_OpenJDKNativeRegister_nativeRegisterNatives(
    JNIEnv *env,
    jclass clazz,
    jstring registerSymbol
) {
    (void) clazz;

    if (env == NULL || registerSymbol == NULL) {
        return -1;
    }

    const char *symbolName = (*env)->GetStringUTFChars(
        env,
        registerSymbol,
        NULL
    );

    if (symbolName == NULL || (*env)->ExceptionCheck(env)) {
        return -1;
    }

    dlerror();

    void *symbol = dlsym(
        RTLD_DEFAULT,
        symbolName
    );

    const char *error = dlerror();

    if (symbol == NULL || error != NULL) {
        LOG_TO_E(
            "dlsym %s failed: %s",
            symbolName,
            error != NULL ? error : "symbol not found"
        );

        (*env)->ReleaseStringUTFChars(
            env,
            registerSymbol,
            symbolName
        );

        return -1;
    }

    int (*registerNativesForClass)(JNIEnv *) =
        (int (*)(JNIEnv *)) symbol;

    int result = registerNativesForClass(env);

    (*env)->ReleaseStringUTFChars(
        env,
        registerSymbol,
        symbolName
    );

    return (jint) result;
}

/*
 * Update Android native library search path.
 */
JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_setLdLibraryPath(
    JNIEnv *env,
    jclass clazz,
    jstring ldLibraryPath
) {
    (void) clazz;

    if (env == NULL || ldLibraryPath == NULL) {
        return;
    }

    const char *path = (*env)->GetStringUTFChars(
        env,
        ldLibraryPath,
        NULL
    );

    if (path == NULL || (*env)->ExceptionCheck(env)) {
        return;
    }

    void *handle = dlopen(
        "libdl.so",
        RTLD_LAZY
    );

    if (handle == NULL) {
        LOG_TO_E(
            "Unable to open libdl.so: %s",
            dlerror()
        );

        (*env)->ReleaseStringUTFChars(
            env,
            ldLibraryPath,
            path
        );

        return;
    }

    dlerror();

    void *symbol = dlsym(
        handle,
        "android_update_LD_LIBRARY_PATH"
    );

    const char *error = dlerror();

    if (symbol == NULL || error != NULL) {
        dlerror();

        symbol = dlsym(
            handle,
            "__loader_android_update_LD_LIBRARY_PATH"
        );

        error = dlerror();
    }

    if (symbol == NULL || error != NULL) {
        LOG_TO_E(
            "Unable to find android_update_LD_LIBRARY_PATH: %s",
            error != NULL ? error : "symbol not found"
        );

        dlclose(handle);

        (*env)->ReleaseStringUTFChars(
            env,
            ldLibraryPath,
            path
        );

        return;
    }

    android_update_LD_LIBRARY_PATH_t updatePath =
        (android_update_LD_LIBRARY_PATH_t) symbol;

    updatePath((char *) path);

    (*env)->ReleaseStringUTFChars(
        env,
        ldLibraryPath,
        path
    );

    dlclose(handle);
}

/*
 * Load a native library globally.
 */
JNIEXPORT jboolean JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_dlopen(
    JNIEnv *env,
    jclass clazz,
    jstring name
) {
    (void) clazz;

    if (env == NULL || name == NULL) {
        return JNI_FALSE;
    }

    const char *libraryName = (*env)->GetStringUTFChars(
        env,
        name,
        NULL
    );

    if (libraryName == NULL || (*env)->ExceptionCheck(env)) {
        return JNI_FALSE;
    }

    void *handle = dlopen(
        libraryName,
        RTLD_GLOBAL | RTLD_LAZY
    );

    if (handle == NULL) {
        const char *error = dlerror();

        LOG_TO_E(
            "DLOPEN: %s failed: %s",
            libraryName,
            error != NULL ? error : "unknown error"
        );
    } else {
        LOG_TO_D(
            "DLOPEN: %s success",
            libraryName
        );

        /*
         * Keep the library loaded globally.
         * Do not call dlclose() here.
         */
    }

    (*env)->ReleaseStringUTFChars(
        env,
        name,
        libraryName
    );

    return handle != NULL ? JNI_TRUE : JNI_FALSE;
}

/*
 * Get the JavaVM pointer.
 */
JNIEXPORT jlong JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_getJavaVMPointer(
    JNIEnv *env,
    jclass clazz
) {
    (void) env;
    (void) clazz;

    if (pojav_environ == NULL ||
        pojav_environ->dalvikJavaVMPtr == NULL) {
        return 0;
    }

    return (jlong) (intptr_t)
        pojav_environ->dalvikJavaVMPtr;
}

/*
 * Convert jobject into a hexadecimal global-reference value.
 */
JNIEXPORT jstring JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_jObjectToString(
    JNIEnv *env,
    jclass clazz,
    jobject object
) {
    (void) clazz;

    if (env == NULL || object == NULL) {
        return NULL;
    }

    jobject globalRef = (*env)->NewGlobalRef(
        env,
        object
    );

    if (globalRef == NULL || (*env)->ExceptionCheck(env)) {
        return NULL;
    }

    char buffer[32];

    snprintf(
        buffer,
        sizeof(buffer),
        "%llx",
        (unsigned long long) (uintptr_t) globalRef
    );

    return (*env)->NewStringUTF(
        env,
        buffer
    );
}

/*
 * Change the current working directory.
 */
JNIEXPORT jint JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_chdir(
    JNIEnv *env,
    jclass clazz,
    jstring nameStr
) {
    (void) clazz;

    if (env == NULL || nameStr == NULL) {
        return -1;
    }

    const char *path = (*env)->GetStringUTFChars(
        env,
        nameStr,
        NULL
    );

    if (path == NULL || (*env)->ExceptionCheck(env)) {
        return -1;
    }

    int result = chdir(path);

    (*env)->ReleaseStringUTFChars(
        env,
        nameStr,
        path
    );

    return (jint) result;
}

/*
 * Get JNIEnv for the current thread.
 * If detached, attach the thread to the VM.
 */
JNIEnv *get_attached_env(JavaVM *jvm) {
    if (jvm == NULL) {
        return NULL;
    }

    JNIEnv *env = NULL;

    jint status = (*jvm)->GetEnv(
        jvm,
        (void **) &env,
        JNI_VERSION_1_4
    );

    if (status == JNI_OK) {
        return env;
    }

    if (status == JNI_EDETACHED) {
        status = (*jvm)->AttachCurrentThread(
            jvm,
            (void **) &env,
            NULL
        );

        if (status == JNI_OK) {
            return env;
        }
    }

    return NULL;
}

/*
 * Notify the Java launcher.
 */
bool notifyLauncher(
    JNIEnv *dvm_env,
    int type,
    int actions[],
    int len
) {
    if (dvm_env == NULL ||
        pojav_environ == NULL ||
        pojav_environ->bridgeClazz == NULL ||
        pojav_environ->method_notifyLauncher == NULL ||
        len < 0 ||
        (len > 0 && actions == NULL)) {
        return false;
    }

    jintArray actionArray = (*dvm_env)->NewIntArray(
        dvm_env,
        len
    );

    if (actionArray == NULL ||
        (*dvm_env)->ExceptionCheck(dvm_env)) {
        return false;
    }

    if (len > 0) {
        (*dvm_env)->SetIntArrayRegion(
            dvm_env,
            actionArray,
            0,
            len,
            (const jint *) actions
        );
    }

    if ((*dvm_env)->ExceptionCheck(dvm_env)) {
        (*dvm_env)->DeleteLocalRef(
            dvm_env,
            actionArray
        );

        return false;
    }

    jboolean result = (*dvm_env)->CallStaticBooleanMethod(
        dvm_env,
        pojav_environ->bridgeClazz,
        pojav_environ->method_notifyLauncher,
        type,
        actionArray
    );

    (*dvm_env)->DeleteLocalRef(
        dvm_env,
        actionArray
    );

    if ((*dvm_env)->ExceptionCheck(dvm_env)) {
        return false;
    }

    return result == JNI_TRUE;
}

/*
 * Copy a Java int[] between JNI environments.
 */
jintArray convertIntArrayJVM(
    JNIEnv *srcEnv,
    JNIEnv *dstEnv,
    jintArray srcIntArray
) {
    if (srcEnv == NULL ||
        dstEnv == NULL ||
        srcIntArray == NULL) {
        return NULL;
    }

    jsize length = (*srcEnv)->GetArrayLength(
        srcEnv,
        srcIntArray
    );

    if ((*srcEnv)->ExceptionCheck(srcEnv)) {
        return NULL;
    }

    jintArray result = (*dstEnv)->NewIntArray(
        dstEnv,
        length
    );

    if (result == NULL ||
        (*dstEnv)->ExceptionCheck(dstEnv)) {
        return NULL;
    }

    if (length == 0) {
        return result;
    }

    jint *values = (*srcEnv)->GetIntArrayElements(
        srcEnv,
        srcIntArray,
        NULL
    );

    if (values == NULL ||
        (*srcEnv)->ExceptionCheck(srcEnv)) {
        (*dstEnv)->DeleteLocalRef(
            dstEnv,
            result
        );

        return NULL;
    }

    (*dstEnv)->SetIntArrayRegion(
        dstEnv,
        result,
        0,
        length,
        values
    );

    (*srcEnv)->ReleaseIntArrayElements(
        srcEnv,
        srcIntArray,
        values,
        JNI_ABORT
    );

    if ((*dstEnv)->ExceptionCheck(dstEnv)) {
        (*dstEnv)->DeleteLocalRef(
            dstEnv,
            result
        );

        return NULL;
    }

    return result;
}
