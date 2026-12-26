//
// Created by Judge on 12/23/2021.
//
#include <chrono>
#include <cstdio>
#include <thread>
#include <string>
#include <cerrno>
#include <android/hardware_buffer.h>
#include <fcntl.h>
#include <unistd.h>
#include <jni.h>
#include <vulkan/vulkan.h>
#include <vulkan/vulkan_android.h>
#include <GLES3/gl32.h>
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <openxr/openxr.h>
#include "launcher_state.h"

static constexpr int LOBBY_POLL_MS = 20;
static constexpr int LOBBY_TIMEOUT_MS = 10000;
static constexpr int LOBBY_SETTLE_MS = 1000;

extern "C"
JNIEXPORT jlong JNICALL
Java_org_vivecraft_util_VLoader_getEGLDisplay(JNIEnv* env, jclass clazz) {
    return reinterpret_cast<jlong>(eglGetCurrentDisplay());
}

extern "C"
JNIEXPORT jlong JNICALL
Java_org_vivecraft_util_VLoader_getEGLContext(JNIEnv* env, jclass clazz) {
    return reinterpret_cast<jlong>(eglGetCurrentContext());
}

extern "C"
JNIEXPORT jlong JNICALL
Java_org_vivecraft_util_VLoader_getEGLConfig(JNIEnv* env, jclass clazz) {
    EGLDisplay display = eglGetCurrentDisplay();
    EGLConfig cfg = EGL_NO_CONFIG_KHR;
    EGLint num_configs = 0;

    // OpenXR needs the config that the context was created with
    EGLint config_id = 0;
    if (eglQueryContext(display, eglGetCurrentContext(), EGL_CONFIG_ID, &config_id) && config_id != 0) {
        const EGLint id_attribs[] = {EGL_CONFIG_ID, config_id, EGL_NONE};
        if (eglChooseConfig(display, id_attribs, &cfg, 1, &num_configs) && num_configs == 1) {
            return reinterpret_cast<jlong>(cfg);
        }
    }

    static const EGLint attribs[] = {
            EGL_RED_SIZE, 8,
            EGL_GREEN_SIZE, 8,
            EGL_BLUE_SIZE, 8,
            EGL_ALPHA_SIZE, 8,
            // Minecraft required on initial 24
            EGL_DEPTH_SIZE, 24,
            EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
            EGL_SURFACE_TYPE, EGL_PBUFFER_BIT,
            EGL_NONE
    };

    eglChooseConfig(display, attribs, &cfg, 1, &num_configs);
    return reinterpret_cast<jlong>(cfg);
}

extern "C"
JNIEXPORT jlong JNICALL
Java_org_vivecraft_util_VLoader_getDalvikVM(JNIEnv* env, jclass clazz) {
    return reinterpret_cast<jlong>(launcher_state.dalvik_vm);
}

extern "C"
JNIEXPORT jlong JNICALL
Java_org_vivecraft_util_VLoader_getDalvikActivity(JNIEnv* env, jclass clazz) {
    return reinterpret_cast<jlong>(launcher_state.activity);
}

extern "C"
JNIEXPORT void JNICALL
Java_org_vivecraft_util_VLoader_setupAndroid(JNIEnv* env, jclass clazz) {
    JNIEnv *newEnv;
    launcher_state.dalvik_vm->AttachCurrentThread(&newEnv, NULL);
    jclass apiClass = launcher_state.api_class;
    jfieldID fieldID = newEnv->GetStaticFieldID(apiClass, "gameReady", "Z");
    newEnv->SetStaticBooleanField(apiClass, fieldID, true);

    // Vivecraft creates its OpenXR instance after this, which fails while the lobby still has one
    jfieldID closedID = newEnv->GetStaticFieldID(apiClass, "lobbyClosed", "Z");
    for (int i = 0; i < LOBBY_TIMEOUT_MS / LOBBY_POLL_MS; i++) {
        if (newEnv->GetStaticBooleanField(apiClass, closedID)) {
            // The session of the lobby was gone for about this long in the versions of Vivecraft that have a fixed wait
            std::this_thread::sleep_for(std::chrono::milliseconds(LOBBY_SETTLE_MS));
            return;
        }
        std::this_thread::sleep_for(std::chrono::milliseconds(LOBBY_POLL_MS));
    }
    printf("QuestCraft: the lobby didn't close its VR session in time\n");
}
