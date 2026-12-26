//
// The part of the speech library Flite that Minecraft's narrator uses, on top of Android's text to speech.
// Minecraft finds these functions through JNA, see com.mojang.text2speech.NarratorLinux.
//
// Flite makes a sound from a text, and then plays it. Android does both at once, so an utterance only
// keeps its text here until it's played.
//

#include <jni.h>
#include <stdlib.h>
#include <string.h>

#define EXPORT __attribute__((visibility("default")))

typedef struct {
    char* text;
    float volume;
} speech_t;

static JavaVM* dalvik_vm;
static jclass narrator_class;
static jmethodID speak_method;

JNIEXPORT void JNICALL
Java_pojlib_engine_Narrator_register(JNIEnv* env, jclass clazz) {
    // Threads of the game can't look up classes of the app, so keep this one
    speak_method = (*env)->GetStaticMethodID(env, clazz, "speak", "([BF)V");
    if (speak_method == NULL) return; // The exception is thrown in Java
    narrator_class = (*env)->NewGlobalRef(env, clazz);
    (*env)->GetJavaVM(env, &dalvik_vm);
}

static void speak(const char* text, float volume) {
    JNIEnv* env;
    if (dalvik_vm == NULL || (*dalvik_vm)->AttachCurrentThread(dalvik_vm, &env, NULL) != JNI_OK) return;

    jsize length = (jsize) strlen(text);
    jbyteArray bytes = (*env)->NewByteArray(env, length);
    if (bytes != NULL) {
        (*env)->SetByteArrayRegion(env, bytes, 0, length, (const jbyte*) text);
        (*env)->CallStaticVoidMethod(env, narrator_class, speak_method, bytes, volume);
    }
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
    // Android ends the app if a thread stops while it's attached, and the game stops this one when it quits
    (*dalvik_vm)->DetachCurrentThread(dalvik_vm);
}

/** @return 0 if it can be used */
EXPORT int flite_init(void) {
    return dalvik_vm == NULL ? -1 : 0;
}

// Up to Minecraft 1.21.4

/** @return the length of the speech in seconds, which the narrator ignores */
EXPORT float flite_text_to_speech(const char* text, __attribute__((unused)) void* voice, __attribute__((unused)) const char* output) {
    if (text != NULL) speak(text, 1.0f);
    return 0.0f;
}

// Since Minecraft 1.21.5

EXPORT void* flite_synth_text(const char* text, __attribute__((unused)) void* voice) {
    speech_t* speech = malloc(sizeof(speech_t));
    if (speech == NULL) return NULL;
    speech->text = strdup(text == NULL ? "" : text);
    speech->volume = 1.0f;
    return speech;
}

EXPORT void* utt_wave(void* utterance) {
    return utterance;
}

/** @param factor the volume, where 65536 is normal */
EXPORT void cst_wave_rescale(void* wave, int factor) {
    if (wave != NULL) ((speech_t*) wave)->volume = (float) factor / 65536.0f;
}

EXPORT int play_wave(void* wave) {
    speech_t* speech = wave;
    if (speech == NULL || speech->text == NULL) return -1;
    speak(speech->text, speech->volume);
    return 0;
}

EXPORT void delete_utterance(void* utterance) {
    speech_t* speech = utterance;
    if (speech == NULL) return;
    free(speech->text);
    free(speech);
}
