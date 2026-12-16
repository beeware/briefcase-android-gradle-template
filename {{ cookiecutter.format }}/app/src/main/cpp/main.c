// The entry point of the pygame app's SDL thread.
//
// SDLActivity runs an SDL app by calling SDL_main() in libmain.so, on a
// dedicated thread (the "SDLThread"). The Python interpreter is managed by
// Chaquopy, from Java, so SDL_main() calls back into Java to run the app's
// main module (MainActivity.runPythonApp()).

#include <jni.h>
#include <android/log.h>

static JavaVM *java_vm = NULL;

// libmain.so is loaded with System.loadLibrary(), so the JavaVM is available.
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    java_vm = vm;
    return JNI_VERSION_1_6;
}

__attribute__((visibility("default")))
int SDL_main(int argc, char *argv[]) {
    JNIEnv *env = NULL;
    jclass main_activity;
    jmethodID run_python_app;
    int ret;

    // SDL_main() is called on SDL's Java thread, so it is already attached
    // to the JavaVM.
    if (java_vm == NULL || (*java_vm)->GetEnv(java_vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) {
        __android_log_print(ANDROID_LOG_ERROR, "MainActivity", "SDL_main: no JNIEnv");
        return 1;
    }

    main_activity = (*env)->FindClass(env, "org/beeware/android/MainActivity");
    if (main_activity == NULL) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
        return 1;
    }
    run_python_app = (*env)->GetStaticMethodID(env, main_activity, "runPythonApp", "()I");
    if (run_python_app == NULL) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
        return 1;
    }

    ret = (*env)->CallStaticIntMethod(env, main_activity, run_python_app);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
        ret = 1;
    }
    (*env)->DeleteLocalRef(env, main_activity);
    return ret;
}
