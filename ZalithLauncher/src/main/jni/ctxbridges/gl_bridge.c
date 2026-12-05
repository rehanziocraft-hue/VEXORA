
bool gl_init() {
    dlsym_EGL();

    // Pastikan semua fungsi EGL penting berjaya dimuatkan.
    if (
        eglGetDisplay_p == NULL ||
        eglInitialize_p == NULL ||
        eglGetError_p == NULL ||
        eglChooseConfig_p == NULL ||
        eglGetConfigAttrib_p == NULL ||
        eglBindAPI_p == NULL ||
        eglCreateContext_p == NULL ||
        eglCreatePbufferSurface_p == NULL ||
        eglCreateWindowSurface_p == NULL ||
        eglDestroyContext_p == NULL ||
        eglDestroySurface_p == NULL ||
        eglMakeCurrent_p == NULL ||
        eglSwapBuffers_p == NULL ||
        eglSwapInterval_p == NULL ||
        eglTerminate_p == NULL ||
        eglQuerySurface_p == NULL
    ) {
        __android_log_print(
            ANDROID_LOG_ERROR,
            g_LogTag,
            "EGL initialization failed: required EGL symbols are missing"
        );
        return false;
    }

    g_EglDisplay = eglGetDisplay_p(EGL_DEFAULT_DISPLAY);

    if (g_EglDisplay == EGL_NO_DISPLAY) {
        __android_log_print(
            ANDROID_LOG_ERROR,
            g_LogTag,
            "eglGetDisplay failed: %04x",
            eglGetError_p()
        );
        return false;
    }

    if (eglInitialize_p(g_EglDisplay, NULL, NULL) != EGL_TRUE) {
        __android_log_print(
            ANDROID_LOG_ERROR,
            g_LogTag,
            "eglInitialize failed: %04x",
            eglGetError_p()
        );

        g_EglDisplay = EGL_NO_DISPLAY;
        return false;
    }

    __android_log_print(
        ANDROID_LOG_INFO,
        g_LogTag,
        "EGL initialized successfully"
    );

    return true;
}
