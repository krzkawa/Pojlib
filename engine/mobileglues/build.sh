#!/bin/sh
# Builds libmobileglues.so with multiview.patch: build.sh <NDK directory> <empty work directory>
set -e
patch=$(cd "$(dirname "$0")" && pwd)/multiview.patch
ndk=$1
git clone https://github.com/MobileGL-Dev/MobileGlues.git "$2/MobileGlues"
cd "$2/MobileGlues"
git checkout e341beb88fea57e9e4153d36efa0ba1333f77dc0
git submodule update --init --depth 1 MobileGlues-cpp/3rdparty/glslang MobileGlues-cpp/3rdparty/SPIRV-Cross \
    MobileGlues-cpp/3rdparty/xxhash MobileGlues-cpp/include/ska
git apply "$patch"
cmake -G Ninja -S MobileGlues-cpp -B build -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_SHARED_LINKER_FLAGS=-Wl,-z,max-page-size=16384
cmake --build build
"$ndk"/toolchains/llvm/prebuilt/*/bin/llvm-strip --strip-unneeded -o "$2/libmobileglues.so" build/libmobileglues.so
