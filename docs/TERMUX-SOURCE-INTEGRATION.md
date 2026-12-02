# Termux source integration — Stage 3C

## Source provenance

This stage uses the supplied `termux-app-0.118.3.zip` archive, corresponding to the upstream Termux app tag `v0.118.3`.

## Vendored modules

| Module | Language / role | Included |
|---|---|---|
| `terminal-emulator` | Java terminal parser, screen buffer, session, input handling | Yes |
| `terminal-emulator/src/main/jni` | C/JNI PTY process creation, resize, wait and close | Yes |
| `terminal-view` | Java Android View, renderer, gestures, text selection | Yes |
| `termux-shared` | Shared Termux app services and utilities | No |
| `app` | Full Termux app activity, services and setup | No |
| Bootstrap | Termux Linux userland and `$PREFIX` packages | No |

The two included modules are local Gradle projects. `app/build.gradle.kts` references `project(":termux:terminal-view")`, and `terminal-view` references `project(":termux:terminal-emulator")`. There is no JitPack coordinate for the terminal engine.

## JNI/package constraint

The native source exports methods with names such as `Java_com_termux_terminal_JNI_createSubprocess`. Therefore the upstream Java package `com.termux.terminal` and class `JNI` must not be renamed unless every corresponding JNI export is changed consistently.

## ShellGPT host adapter

`app/src/main/java/com/suirei/shellgpt/terminal/TermuxTerminalController.java` owns one upstream `TerminalSession`. Kotlin's `ShellGptViewModel` owns the controller lifecycle. The Compose screen creates and releases only the `TerminalView` attachment; it does not create another session.

## Runtime limitation

The PTY initially launches `/system/bin/sh`. Copying the terminal libraries does not install Termux's bootstrap. `pkg`, `apt`, `$PREFIX`, and Termux's package repository are outside this stage.
