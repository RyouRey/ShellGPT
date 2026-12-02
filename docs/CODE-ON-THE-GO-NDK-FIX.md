# Code On The Go NDK build fix

## What changed

- Replaced the `externalNativeBuild.ndkBuild` Gradle integration in `termux/terminal-emulator` with `externalNativeBuild.cmake`.
- Added `termux/terminal-emulator/src/main/cpp/CMakeLists.txt`.
- CMake builds the existing `src/main/jni/termux.c` as a shared library named `termux`, producing `libtermux.so`.
- Restricted this module's ABI filter to `arm64-v8a`, matching the supplied Code On The Go sample and target device.
- Set `ndkVersion` to `29.0.14206865`, matching the sample project's NDK configuration.
- Corrected the JNI cleanup call to release `cwd` using the `cwd` jstring.

## What did not change

- `com.termux.terminal.JNI` and its `System.loadLibrary("termux")` call remain unchanged.
- The JNI C export names and single-PTY implementation remain unchanged.
- Termux Java sources and package names remain unchanged.
- `Android.mk` remains in the source tree for provenance/reference, but Gradle no longer invokes it.

## Why this addresses the reported failure

The previous build failed while launching `ndk-build` on an Android ARM64 host, where its host-architecture detection reported `aarch64` as unsupported. The supplied Code On The Go sample uses CMake with NDK `29.0.14206865`. This patch uses that same build route and NDK version, so it avoids the failing `ndk-build` host-detection path.

This is a build-configuration adaptation, not proof of a successful build on the device. Run `:app:assembleDebug` in Code On The Go and share the first failing task plus its complete error if one remains.
