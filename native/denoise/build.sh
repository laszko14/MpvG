#!/usr/bin/env bash
# Rebuilds app/src/main/jniLibs/arm64-v8a/libmpvg_denoise.so, see README.md.
# Usage: ANDROID_NDK=/path/to/android-ndk-r29 build.sh   (needs Rust: rustup target add aarch64-linux-android)
set -euo pipefail
: "${ANDROID_NDK:?set ANDROID_NDK to the unpacked NDK r29}"
cd "$(dirname "$0")"

tools="$ANDROID_NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
export CC_aarch64_linux_android="$tools/aarch64-linux-android26-clang"
export AR_aarch64_linux_android="$tools/llvm-ar"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$CC_aarch64_linux_android"
export CARGO_TARGET_DIR="${CARGO_TARGET_DIR:-$(mktemp -d)}"
cargo build --release --locked --target aarch64-linux-android

out=../../app/src/main/jniLibs/arm64-v8a
mkdir -p "$out"
cp "$CARGO_TARGET_DIR/aarch64-linux-android/release/libmpvg_denoise.so" "$out/"
ls -l "$out/libmpvg_denoise.so"
