//
// The narrator loads the voice of Flite as a library of its own, and passes what this returns to libflite.
// Android uses the voice from the headset's settings, so there is nothing in it.
//

#include <stddef.h>

__attribute__((visibility("default")))
void* register_cmu_us_kal16(__attribute__((unused)) const char* voice_directory) {
    static char voice;
    return &voice;
}
