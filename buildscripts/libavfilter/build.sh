#!/usr/bin/env bash
# Rebuilds app/src/main/jniLibs/arm64-v8a/libavfilter.so, see README.md.
# Usage: ANDROID_NDK=/path/to/android-ndk-r29 build.sh [work dir]
set -euo pipefail

# What app/libs/mpv-android-lib-v0.0.1.aar was built from. All of its FFmpeg libraries must stay on one commit.
FFMPEG_COMMIT=5ba2525c7affc29cbd99e6266946b382d3fffe8b
NDK_REVISION=29.0.14206865
LADSPA_H_SHA256=c72ceb7383f159a944bfe80b1b155795857026aea1155dbe4ecf1664354320ad

: "${ANDROID_NDK:?set ANDROID_NDK to the unpacked NDK r29}"
grep -q "Pkg.Revision = $NDK_REVISION" "$ANDROID_NDK/source.properties" || { echo "NDK $NDK_REVISION needed" >&2; exit 1; }

repo=$(cd "$(dirname "$0")/../.." && pwd)
work=${1:-$(mktemp -d)}
mkdir -p "$work/include" "$work/build"
work=$(cd "$work" && pwd)

if [ ! -d "$work/ffmpeg" ]; then
  git init -q "$work/ffmpeg"
  git -C "$work/ffmpeg" fetch -q --depth 1 https://github.com/FFmpeg/FFmpeg.git "$FFMPEG_COMMIT"
fi
git -C "$work/ffmpeg" checkout -q "$FFMPEG_COMMIT"

curl -sSfL -o "$work/include/ladspa.h" https://www.ladspa.org/ladspa_sdk/ladspa.h.txt
echo "$LADSPA_H_SHA256  $work/include/ladspa.h" | sha256sum -c --quiet

export PATH="$ANDROID_NDK/toolchains/llvm/prebuilt/linux-x86_64/bin:$PATH"
cd "$work/build"
# The options of the .aar (see `strings libavutil.so`) without mbedtls and dav1d, which libavfilter does not use,
# plus LADSPA
../ffmpeg/configure --target-os=android --enable-cross-compile --cross-prefix=aarch64-linux-android- \
  --cc=aarch64-linux-android24-clang --pkg-config=pkg-config --nm=llvm-nm --ar=llvm-ar --ranlib=llvm-ranlib \
  --strip=llvm-strip --arch=aarch64 --cpu=armv8-a --enable-jni --enable-mediacodec --disable-vulkan \
  --disable-static --enable-shared --enable-gpl --enable-version3 --disable-stripping --disable-doc \
  --disable-programs --disable-muxers --disable-encoders --disable-devices --enable-encoder='mjpeg,png' \
  --enable-muxer='mov,matroska,mpegts' --enable-ladspa --extra-cflags=-I../include
make -j"$(nproc)" libavfilter/libavfilter.so

out="$repo/app/src/main/jniLibs/arm64-v8a"
mkdir -p "$out"
llvm-strip --strip-all -o "$out/libavfilter.so" libavfilter/libavfilter.so
ls -l "$out/libavfilter.so"
