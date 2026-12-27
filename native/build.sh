#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-only
# Builds the JavaScript engine for plugins (QuickJS and engine.c) for every system but the iPhone, which has one of its own.
# The results are kept in the repository, so the app itself needs no C compiler. To make them again:
#   pip install ziglang==0.14.1
#   JAVA_HOME=/path/to/jdk NDK=/path/to/android-ndk-r27c native/build.sh
set -e
cd "$(dirname "$0")"
OUT=../composeApp/src
C="engine.c quickjs/quickjs.c quickjs/libregexp.c quickjs/libunicode.c quickjs/dtoa.c"
FLAGS="-O2 -std=gnu11 -fvisibility=hidden -ffunction-sections -fdata-sections -fno-math-errno -D_GNU_SOURCE -DNDEBUG -w"
JNI="-I$JAVA_HOME/include"
desktop() { # zig's name of the system, folder, file, more
  mkdir -p "$OUT/desktopMain/resources/native/$2"
  python3 -m ziglang cc -target "$1" $FLAGS "${@:4}" $JNI -shared -s -o "$OUT/desktopMain/resources/native/$2/$3" $C
}
desktop x86_64-linux-gnu.2.17 linux-x64 libnoderaftjs.so -fPIC -I"$JAVA_HOME/include/linux" -Wl,--gc-sections -lm -lpthread
desktop aarch64-linux-gnu.2.17 linux-arm64 libnoderaftjs.so -fPIC -I"$JAVA_HOME/include/linux" -Wl,--gc-sections -lm -lpthread
desktop x86_64-windows-gnu windows-x64 noderaftjs.dll -Iwindows
rm -f "$OUT"/desktopMain/resources/native/windows-x64/*.pdb "$OUT"/desktopMain/resources/native/windows-x64/*.lib
android() { # compiler, folder
  mkdir -p "$OUT/androidMain/jniLibs/$2"
  "$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/$1" $FLAGS -fPIC -shared -s -Wl,--gc-sections -Wl,-z,max-page-size=16384 -o "$OUT/androidMain/jniLibs/$2/libnoderaftjs.so" $C -lm
}
android aarch64-linux-android26-clang arm64-v8a
android armv7a-linux-androideabi26-clang armeabi-v7a
android x86_64-linux-android26-clang x86_64
ls -la "$OUT"/desktopMain/resources/native/*/* "$OUT"/androidMain/jniLibs/*/*
