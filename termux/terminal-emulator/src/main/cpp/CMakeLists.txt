cmake_minimum_required(VERSION 3.10.2)

project(termux_pty C)

# Keep the upstream Termux PTY implementation and JNI export names intact.
# CMake compiles this source directly; no ndk-build wrapper or host bash is needed.
add_library(termux SHARED
    ../jni/termux.c
)

target_compile_options(termux PRIVATE
    -std=c11
    -Wall
    -Wextra
    -Os
)

find_library(log-lib log)
target_link_libraries(termux ${log-lib})
