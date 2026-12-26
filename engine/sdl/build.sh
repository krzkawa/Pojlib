#!/bin/sh
# Builds libSDL3.so with headless.patch: build.sh <NDK directory> <empty work directory>
set -e
here=$(cd "$(dirname "$0")" && pwd)
mojoexec=$here/../../src/main/jni/mojolauncher/mojoexec/include
ndk=$1
git clone https://github.com/MojoLauncher/MojoSDL.git "$2/MojoSDL"
cd "$2/MojoSDL"
git checkout 4c885be2
git apply "$here/headless.patch"
# Pojlib builds the real library, this one is only for the linker
"$ndk"/toolchains/llvm/prebuilt/*/bin/clang --target=aarch64-linux-android26 -shared -I"$mojoexec" \
    -Wl,-soname,libmojoexec.so -o libmojoexec.so -x c - <<'C'
#include <mojoexec.h>
mojoexec_renderspec_t mojoexec_renderspec;
void* mojoexec_acq_vulkan_handle() { return 0; }
void* mojoexec_acq_egl_handle() { return 0; }
void mojoexec_make_bigcore_affine() {}
C
# The game only uses SDL for its window. Controllers go through OpenXR, and sound through OpenAL.
cmake -G Ninja -S . -B build -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_C_FLAGS="-I$mojoexec" -DCMAKE_SHARED_LINKER_FLAGS="$PWD/libmojoexec.so -Wl,-z,max-page-size=16384" \
    -DSDL_SHARED=ON -DSDL_STATIC=OFF -DSDL_TESTS=OFF -DSDL_EXAMPLES=OFF -DSDL_ANDROID_JAR=OFF \
    -DSDL_CAMERA=OFF -DSDL_JOYSTICK=OFF -DSDL_HAPTIC=OFF -DSDL_HIDAPI=OFF -DSDL_SENSOR=OFF -DSDL_GPU=OFF -DSDL_RENDER=OFF
cmake --build build
"$ndk"/toolchains/llvm/prebuilt/*/bin/llvm-strip --strip-unneeded -o "$2/libSDL3.so" build/libSDL3.so
