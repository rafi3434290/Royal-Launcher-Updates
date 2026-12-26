cmake_minimum_required(VERSION 3.22.1)
project(royal_native_engine LANGUAGES C)

# Royal Launcher Native Execution Engine (GPL-3.0)
# Target ABI: arm64-v8a only (keeps APK lightweight)
set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

find_library(LOG_LIB log REQUIRED)
find_library(ANDROID_LIB android REQUIRED)
find_library(EGL_LIB EGL REQUIRED)
find_library(GLESV2_LIB GLESv2 REQUIRED)
find_library(DL_LIB dl REQUIRED)

# Shared GLFW 3.3 compatible shim for LWJGL3 on Android (ANativeWindow + EGL)
add_library(glfw SHARED
    royal_glfw.c
)
target_include_directories(glfw PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
target_compile_options(glfw PRIVATE
    -O2
    -Wall
    -Wextra
    -Wno-unused-parameter
    -fvisibility=default
)
target_link_libraries(glfw
    ${ANDROID_LIB}
    ${EGL_LIB}
    ${GLESV2_LIB}
    ${LOG_LIB}
    m
    pthread
)

# Core JNI execution engine: OpenJDK libjvm.so loader, ANativeWindow binding,
# stdout/stderr pipe logger, and LWJGL/GLFW input event dispatcher.
add_library(pojavexec SHARED
    royal_pojavexec.c
)
target_include_directories(pojavexec PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
target_compile_options(pojavexec PRIVATE
    -O2
    -Wall
    -Wextra
    -Wno-unused-parameter
    -fvisibility=default
)
target_link_libraries(pojavexec
    glfw
    ${ANDROID_LIB}
    ${EGL_LIB}
    ${GLESV2_LIB}
    ${LOG_LIB}
    ${DL_LIB}
    m
    pthread
)
