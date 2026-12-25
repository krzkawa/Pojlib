//
// What the game's JVM needs to know about the Unity app that it runs in.
//

#ifndef QUESTCRAFT_LAUNCHER_STATE_H
#define QUESTCRAFT_LAUNCHER_STATE_H

#include <jni.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct {
    JavaVM* dalvik_vm;
    // Global references of the Dalvik VM
    jobject activity;
    jclass api_class;
} launcher_state_t;

// In a library of its own, because libvloader and libqcxr have to see the same state
extern launcher_state_t launcher_state;

#ifdef __cplusplus
}
#endif

#endif //QUESTCRAFT_LAUNCHER_STATE_H
