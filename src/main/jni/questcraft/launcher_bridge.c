//
// Links the engine to QuestCraft's Unity launcher.
//

#include <stdbool.h>
#include <stdio.h>
#include <signal.h>
#include <unistd.h>

#include <environ/environ.h>
#include <utils.h>
#include <stdio_is.h>
#include "launcher_bridge.h"

void questcraft_on_dalvik_load(JNIEnv* dalvikEnv) {
    jclass apiClass = (*dalvikEnv)->FindClass(dalvikEnv, "pojlib/API");
    pojav_environ->apiClass = (*dalvikEnv)->NewGlobalRef(dalvikEnv, apiClass);
    pojav_environ->method_restartUnity = (*dalvikEnv)->GetStaticMethodID(
            dalvikEnv, pojav_environ->bridgeClazz, "restartUnitySession", "(Landroid/app/Activity;)V");
}

void questcraft_restart_unity(void) {
    if (pojav_environ->activity == NULL) return;
    TRY_ATTACH_ENV(dalvikEnv, pojav_environ->dalvikJavaVMPtr, "restartUnitySession failed!\n", return;);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, pojav_environ->bridgeClazz,
                                       pojav_environ->method_restartUnity, pojav_environ->activity);
}

/**
 * Called by Amethyst's jre_launcher after a fatal signal in the game's JVM. Amethyst opens a dialog
 * here, but a 2D dialog can't be used from inside a headset, so go back to the launcher instead.
 */
_Noreturn void nominal_exit(int code, bool is_signal) {
    printf("QuestCraft: the game stopped with %s %d, returning to the launcher\n",
           is_signal ? "signal" : "exit code", code);
    fflush(stdout);
    questcraft_restart_unity();
    // The launcher kills the process as soon as Unity has been relaunched
    sleep(10);
    killpg(getpgrp(), SIGKILL);
    while (1) {}
}
