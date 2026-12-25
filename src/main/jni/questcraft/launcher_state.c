#include "launcher_state.h"

#include <dlfcn.h>
#include <stdio.h>

launcher_state_t launcher_state;

JNIEXPORT void JNICALL
Java_pojlib_util_VLoader_setAndroidInitInfo(JNIEnv* env, __attribute__((unused)) jclass clazz, jobject activity) {
    (*env)->GetJavaVM(env, &launcher_state.dalvik_vm);
    jclass api_class = (*env)->FindClass(env, "pojlib/API");
    if (api_class == NULL) return; // The exception is thrown in Java
    launcher_state.api_class = (*env)->NewGlobalRef(env, api_class);
    launcher_state.activity = (*env)->NewGlobalRef(env, activity);
}

// System.load() would call JNI_OnLoad with the wrong VM, these libraries are for the game's JVM
JNIEXPORT jboolean JNICALL
Java_pojlib_util_JREUtils_dlopen(JNIEnv* env, __attribute__((unused)) jclass clazz, jstring path) {
    const char* library = (*env)->GetStringUTFChars(env, path, NULL);
    if (library == NULL) return JNI_FALSE;
    void* handle = dlopen(library, RTLD_GLOBAL | RTLD_LAZY);
    if (handle == NULL) printf("QuestCraft: %s\n", dlerror());
    (*env)->ReleaseStringUTFChars(env, path, library);
    return handle != NULL;
}
