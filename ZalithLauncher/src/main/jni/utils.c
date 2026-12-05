
#include <jni.h>
#include <dlfcn.h>
#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>
#include <stdint.h>
#include <stdbool.h>

#include "logger/logger.h"
#include "utils.h"

typedef int (*Main_Function_t)(int, char**);
typedef void (*android_update_LD_LIBRARY_PATH_t)(char*);

long shared_awt_surface;

/*
 * Convert Java String[] to native char**.
 * The returned array and its UTF strings must be released
 * with free_char_array().
 */
char** convert_to_char_array(JNIEnv *env, jobjectArray jstringArray) {
    if (env == NULL || jstringArray == NULL) {
        return NULL;
    }

    jsize num_rows = (*env)->GetArrayLength(env, jstringArray);
    if ((*env)->ExceptionCheck(env)) {
        return NULL;
    }

    char **cArray = calloc((size_t) num_rows + 1, sizeof(char *));
    if (cArray == NULL) {
        return NULL;
    }

    for (jsize i = 0; i < num_rows; i++) {
        jstring row = (jstring) (*env)->GetObjectArrayElement(
            env, jstringArray, i
        );

        if (row == NULL || (*env)->ExceptionCheck(env)) {
            if (row != NULL) {
                (*env)->DeleteLocalRef(env, row);
            }

            for (jsize j = 0; j < i; j++) {
                jstring previous = (jstring) (*env)->GetObjectArrayElement(
                    env, jstringArray, j
                );

                if (previous != NULL && cArray[j] != NULL) {
                    (*env)->ReleaseStringUTFChars(
                        env, previous, cArray[j]
                    );
                }

                if (previous != NULL) {
                    (*env)->DeleteLocalRef(env, previous);
                }
            }

            free(cArray);
            return NULL;
        }

        cArray[i] = (*env)->GetStringUTFChars(env, row, NULL);

        (*env)->DeleteLocalRef(env, row);

        if (cArray[i] == NULL || (*env)->ExceptionCheck(env)) {
            for (jsize j = 0; j < i; j++) {
                jstring previous = (jstring) (*env)->GetObjectArrayElement(
                    env, jstringArray, j
                );

                if (previous != NULL && cArray[j] != NULL) {
                    (*env)->ReleaseStringUTFChars(
                        env, previous, cArray[j]
                    );
                }

                if (previous != NULL) {
                    (*env)->DeleteLocalRef(env, previous);
                }
            }

            free(cArray);
            return NULL;
        }
    }

    return cArray;
}

/*
 * Convert native char** to Java String[].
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

    jclass stringClass = (*env)->FindClass(env, "java/lang/String");
    if (stringClass == NULL || (*env)->ExceptionCheck(env)) {
        return NULL;
    }

    jobjectArray resultArr = (*env)->NewObjectArray(
        env, num_rows, stringClass, NULL
    );

    (*env)->DeleteLocalRef(env, stringClass);

    if (resultArr == NULL || (*env)->ExceptionCheck(env)) {
        return NULL;
    }

    for (int i = 0; i < num_rows; i++) {
        if (charArray[i] == NULL) {
            continue;
        }

        jstring row = (*env)->NewStringUTF(env, charArray[i]);

        if (row == NULL || (*env)->ExceptionCheck(env)) {
            if (row != NULL) {
                (*env)->DeleteLocalRef(env, row);
            }

            (*env)->DeleteLocalRef(env, resultArr);
            return NULL;
        }

        (*env)->SetObjectArrayElement(env, resultArr, i, row);
        (*env)->DeleteLocalRef(env, row);

        if ((*env)->ExceptionCheck(env)) {
            (*env)->DeleteLocalRef(env, resultArr);
            return NULL;
        }
    }

    return resultArr;
}

/*
 * Release UTF strings and the native pointer array.
 */
void free_char_array(
    JNIEnv *env,
    jobjectArray jstringArray,
    const char **charArray
) {
    if (env == NULL || jstringArray == NULL || charArray == NULL) {
        return;
    }

    jsize num_rows = (*env)->GetArrayLength(env, jstringArray);

    if ((*env)->ExceptionCheck(env)) {
        return;
    }

    for (jsize i = 0; i < num_rows; i++) {
        if (charArray[i] == NULL) {
            continue;
        }

        jstring row = (jstring) (*env)->GetObjectArrayElement(
            env, jstringArray, i
        );

        if (row != NULL) {
            (*env)->ReleaseStringUTFChars(env, row, charArray[i]);
            (*env)->DeleteLocalRef(env, row);
        }
    }

    free((void *) charArray);
}

jstring convertStringJVM(
    JNIEnv *srcEnv,
    JNIEnv *dstEnv,
    jstring srcStr
) {
    if (srcEnv == NULL || dstEnv == NULL || srcStr == NULL) {
        return NULL;
    }

    const char *srcStrC = (*srcEnv)->GetStringUTFChars(
        srcEnv, srcStr, NULL
    );

    if (srcStrC == NULL) {
        return NULL;
    }

    jstring dstStr = (*dstEnv)->NewStringUTF(dstEnv, srcStrC);

    (*srcEnv)->ReleaseStringUTFChars(srcEnv, srcStr, srcStrC);

    return dstStr;
}

JNIEXPORT jlong JNICALL
Java_android_view_Surface_nativeGetBridgeSurfaceAWT(
    JNIEnv *env,
    jclass clazz
) {
    return (jlong) shared_awt_surface;
}

JNIEXPORT jint JNICALL
Java_android_os_OpenJDKNativeRegister_nativeRegisterNatives(
    JNIEnv *env,
    jclass clazz,
    jstring registerSymbol
) {
    if (env == NULL || registerSymbol == NULL) {
        return -1;
    }

    const char *register_symbol_c = (*env)->GetStringUTFChars(
        env, registerSymbol, NULL
    );

    if (register_symbol_c == NULL) {
        return -1;
    }

    dlerror();
    void *symbol = dlsym(RTLD_DEFAULT, register_symbol_c);
    const char *error = dlerror();

    if (symbol == NULL || error != NULL) {
        LOG_TO_E(
            "dlsym %s failed: %s",
            register_symbol_c,
            error != NULL ? error : "symbol not found"
        );

        (*env)->ReleaseStringUTFChars(
            env, registerSymbol, register_symbol_c
        );

        return -1;
    }

    int (*registerNativesForClass)(JNIEnv*) =
        (int (*)(JNIEnv*)) symbol;

    int result = registerNativesForClass(env);

    (*env)->ReleaseStringUTFChars(
        env, registerSymbol, register_symbol_c
    );

    return (jint) result;
}

JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_setLdLibraryPath(
    JNIEnv *env,
    jclass clazz,
    jstring ldLibraryPath
) {
    if (env == NULL || ldLibraryPath == NULL) {
        return;
    }

    const char *ldLibPathUtf = (*env)->GetStringUTFChars(
        env, ldLibraryPath, NULL
    );

    if (ldLibPathUtf == NULL) {
        return;
    }

    void *libdl_handle = dlopen("libdl.so", RTLD_LAZY);

    if (libdl_handle == NULL) {
        LOG_TO_E("Unable to open libdl.so: %s", dlerror());

        (*env)->ReleaseStringUTFChars(
            env, ldLibraryPath, ldLibPathUtf
        );
        return;
    }

    dlerror();
    void *updateLdLibPath = dlsym(
        libdl_handle, "android_update_LD_LIBRARY_PATH"
    );

    const char *error = dlerror();

    if (updateLdLibPath == NULL || error != NULL) {
        dlerror();
        updateLdLibPath = dlsym(
            libdl_handle,
            "__loader_android_update_LD_LIBRARY_PATH"
        );
        error = dlerror();
    }

    if (updateLdLibPath == NULL || error != NULL) {
        LOG_TO_E(
            "Unable to find android_update_LD_LIBRARY_PATH: %s",
            error != NULL ? error : "symbol not found"
        );

        dlclose(libdl_handle);

        (*env)->ReleaseStringUTFChars(
            env, ldLibraryPath, ldLibPathUtf
        );
        return;
    }

    android_update_LD_LIBRARY_PATH_t updateFunction =
        (android_update_LD_LIBRARY_PATH_t) updateLdLibPath;

    updateFunction((char *) ldLibPathUtf);

    (*env)->ReleaseStringUTFChars(
        env, ldLibraryPath, ldLibPathUtf
    );

    dlclose(libdl_handle);
}

JNIEXPORT jboolean JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_dlopen(
    JNIEnv *env,
    jclass clazz,
    jstring name
) {
    if (env == NULL || name == NULL) {
        return JNI_FALSE;
    }

    const char *nameUtf = (*env)->GetStringUTFChars(
        env, name, NULL
    );

    if (nameUtf == NULL) {
        return JNI_FALSE;
    }

    void *handle = dlopen(
        nameUtf,
        RTLD_GLOBAL | RTLD_LAZY
    );

    if (handle == NULL) {
        const char *error = dlerror();

        LOG_TO_E(
            "DLOPEN: %s failed: %s",
            nameUtf,
            error != NULL ? error : "unknown error"
        );
    } else {
        LOG_TO_D("DLOPEN: %s success", nameUtf);

        /*
         * Do not dlclose here.
         * The library is intentionally kept loaded globally.
         */
    }

    (*env)->ReleaseStringUTFChars(env, name, nameUtf);

    return handle != NULL ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_getJavaVMPointer(
    JNIEnv *env,
    jclass clazz
) {
    if (pojav_environ == NULL ||
        pojav_environ->dalvikJavaVMPtr == NULL) {
        return 0;
    }

    return (jlong) (intptr_t) pojav_environ->dalvikJavaVMPtr;
}

JNIEXPORT jstring JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_jObjectToString(
    JNIEnv *env,
    jclass clazz,
    jobject object
) {
    if (env == NULL || object == NULL) {
        return NULL;
    }

    jobject global_ref = (*env)->NewGlobalRef(env, object);

    if (global_ref == NULL) {
        return NULL;
    }

    char buf[32];

    snprintf(
        buf,
        sizeof(buf),
        "%llx",
        (unsigned long long) (uintptr_t) global_ref
    );

    return (*env)->NewStringUTF(env, buf);
}

JNIEXPORT jint JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_chdir(
    JNIEnv *env,
    jclass clazz,
    jstring nameStr
) {
    if (env == NULL || nameStr == NULL) {
        return -1;
    }

    const char *name = (*env)->GetStringUTFChars(
        env, nameStr, NULL
    );

    if (name == NULL) {
        return -1;
    }

    int retval = chdir(name);

    (*env)->ReleaseStringUTFChars(env, nameStr, name);

    return retval;
}

JNIEnv* get_attached_env(JavaVM* jvm) {
    if (jvm == NULL) {
        return NULL;
    }

    JNIEnv *env = NULL;

    jint status = (*jvm)->GetEnv(
        jvm,
        (void**) &env,
        JNI_VERSION_1_4
    );

    if (status == JNI_OK) {
        return env;
    }

    if (status == JNI_EDETACHED) {
        if ((*jvm)->AttachCurrentThread(
            jvm,
            (void**) &env,
            NULL
        ) == JNI_OK) {
            return env;
        }
    }

    return NULL;
}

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
        dvm_env, len
    );

    if (actionArray == NULL) {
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
        (*dvm_env)->DeleteLocalRef(dvm_env, actionArray);
        return false;
    }

    jboolean result = (*dvm_env)->CallStaticBooleanMethod(
        dvm_env,
        pojav_environ->bridgeClazz,
        pojav_environ->method_notifyLauncher,
        type,
        actionArray
    );

    (*dvm_env)->DeleteLocalRef(dvm_env, actionArray);

    if ((*dvm_env)->ExceptionCheck(dvm_env)) {
        return false;
    }

    return result == JNI_TRUE;
}

jintArray convertIntArrayJVM(
    JNIEnv *srcEnv,
    JNIEnv *dstEnv,
    jintArray srcIntArray
) {
    if (srcEnv == NULL || dstEnv == NULL ||
        srcIntArray == NULL) {
        return NULL;
    }

    jsize len = (*srcEnv)->GetArrayLength(
        srcEnv, srcIntArray
    );

    if ((*srcEnv)->ExceptionCheck(srcEnv)) {
        return NULL;
    }

    jintArray dstIntArray = (*dstEnv)->NewIntArray(
        dstEnv, len
    );

    if (dstIntArray == NULL) {
        return NULL;
    }

    if (len == 0) {
        return dstIntArray;
    }

    jint *srcPtr = (*srcEnv)->GetIntArrayElements(
        srcEnv, srcIntArray, NULL
    );

    if (srcPtr == NULL) {
        (*dstEnv)->DeleteLocalRef(dstEnv, dstIntArray);
        return NULL;
    }

    (*dstEnv)->SetIntArrayRegion(
        dstEnv,
        dstIntArray,
        0,
        len,
        srcPtr
    );

    (*srcEnv)->ReleaseIntArrayElements(
        srcEnv,
        srcIntArray,
        srcPtr,
        JNI_ABORT
    );

    if ((*dstEnv)->ExceptionCheck(dstEnv)) {
        (*dstEnv)->DeleteLocalRef(dstEnv, dstIntArray);
        return NULL;
    }

    return dstIntArray;
}
