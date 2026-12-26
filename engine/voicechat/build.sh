#!/bin/bash
# Builds the codecs of Simple Voice Chat for Android. The mod only brings them for desktop Linux, whose C library
# Android doesn't have. NativeReplacements.java tells the game's JVM to load these instead.
# Usage: ANDROID_NDK=... engine/voicechat/build.sh [output folder]. Needs git, CMake and Ninja.
set -euo pipefail

here=$(cd "$(dirname "$0")" && pwd)
output=$(realpath -m "${1:-build/voicechat}")
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$output"

# name, tag, and the commit the tag had when this was tested
build() {
    local name=$1 tag=$2 commit=$3
    git clone -q -c advice.detachedHead=false --depth 1 --branch "$tag" "https://github.com/henkelmax/$name" "$work/$name"
    [ "$(git -C "$work/$name" rev-parse HEAD)" = "$commit" ] || { echo "$name $tag isn't $commit" >&2; exit 1; }

    if [ "$name" = rnnoise4j ]; then
        # Its build downloads the whole model to get the layout. We have the layout, and the mod brings the model.
        python3 - "$work/$name/native/CMakeLists.txt" "$here" <<'P'
import re, sys
path, here = sys.argv[1:]
text = open(path).read()
start = text.index('set(RNNOISE_DATA_ARCHIVE')
end = text.index('include(FetchContent)')
text = text[:start] + text[end:]
text = text.replace('${RNNOISE_DATA}/src/rnnoise_data_little.h', here + '/rnnoise_data.h')
text = text.replace('${RNNOISE_DATA}/src/rnnoise_data_little_dummy.c', here + '/rnnoise_data.c')
open(path, 'w').write(text)
P
        # Tools to train and export models, which need the parts of the model that we don't have
        sed -i '/^add_library(rnnoise-static/i list(FILTER RNNOISE_SRC EXCLUDE REGEX "/(dump_|write_weights)")' \
            "$work/$name/native/cmake/rnnoise/CMakeLists.txt"
    elif [ "$name" = lame4j ]; then
        # It names a commit of minimp3, but then uses the newest one
        sed -i '/minimp3.git/{n;s/GIT_TAG master/GIT_TAG ${MINIMP3_VERSION}/}' "$work/$name/native/CMakeLists.txt"
        grep -q 'GIT_TAG ${MINIMP3_VERSION}' "$work/$name/native/CMakeLists.txt"
    fi

    cmake -G Ninja -S "$work/$name/native" -B "$work/$name/build" \
        -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK/build/cmake/android.toolchain.cmake" \
        -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DCMAKE_BUILD_TYPE=Release \
        -DCMAKE_POSITION_INDEPENDENT_CODE=ON \
        -DCMAKE_C_FLAGS="-O3 -fvisibility=hidden -ffunction-sections -fdata-sections" \
        -DCMAKE_SHARED_LINKER_FLAGS="-Wl,--gc-sections -Wl,-z,max-page-size=16384" > /dev/null
    cmake --build "$work/$name/build" --target "$name" > "$work/$name.log" 2>&1 || { tail -40 "$work/$name.log" >&2; exit 1; }
    "$ANDROID_NDK"/toolchains/llvm/prebuilt/*/bin/llvm-strip -o "$output/lib$name.so" "$work/$name/build/lib$name.so"
}

build opus4j 2.1.3 fb825a992a3aaa61ed4ae4b47ec562394c5715e2
build rnnoise4j 2.1.3 adf3a3dba31626a58985b01dbd542c34811d19b9
build lame4j 2.1.5 aa02bca4c389e3c5efe464a57a6741dfc1ddfc4e
build speex4j 1.0.3 e4eaec7c6fa6ddd2cdbece2cd79799f0f30dbf03
(cd "$output" && sha256sum lib*4j.so)
