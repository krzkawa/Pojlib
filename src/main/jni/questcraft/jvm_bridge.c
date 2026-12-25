//
// Native half of the launcher bridge agent that runs inside the game's JVM (see /jre_bridge).
// This is a library of its own because a JNI library can only belong to one class loader, and
// libpojavexec already belongs to the one that loaded LWJGL.
//

#include <jni.h>
#include "launcher_bridge.h"

JNIEXPORT void JNICALL
Java_org_questcraft_bridge_LauncherBridge_restartUnitySession(__attribute__((unused)) JNIEnv* env,
                                                              __attribute__((unused)) jclass clazz) {
    questcraft_restart_unity();
}
