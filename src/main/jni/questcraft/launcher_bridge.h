//
// Links the engine to QuestCraft's Unity launcher.
//

#ifndef QUESTCRAFT_LAUNCHER_BRIDGE_H
#define QUESTCRAFT_LAUNCHER_BRIDGE_H

#include <jni.h>

/** Caches the classes and methods the launcher needs. Called once, from the Dalvik JNI_OnLoad. */
void questcraft_on_dalvik_load(JNIEnv* dalvikEnv);

/** Starts the Unity launcher again. Android then kills this process. */
void questcraft_restart_unity(void);

#endif //QUESTCRAFT_LAUNCHER_BRIDGE_H
