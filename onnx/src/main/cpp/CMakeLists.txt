cmake_minimum_required(VERSION 3.22.1)

project("naira_mithi")

# Prebuilt libraries shipped in src/main/jniLibs (packaged by the android library).
add_library(onnxruntime SHARED IMPORTED)
set_target_properties(onnxruntime PROPERTIES
    IMPORTED_LOCATION ${CMAKE_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libonnxruntime.so
)

# eSpeak NG (GPLv3) prebuilt for Android, used only for phonemization.
add_library(espeak-ng SHARED IMPORTED)
set_target_properties(espeak-ng PROPERTIES
    IMPORTED_LOCATION ${CMAKE_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libttsespeak.so
)

add_library(mithi_jni SHARED
    mithi_jni.c
)

target_include_directories(mithi_jni PRIVATE
    ${CMAKE_SOURCE_DIR}/include
    ${CMAKE_SOURCE_DIR}/include/espeak-ng
)

target_link_libraries(mithi_jni
    onnxruntime
    espeak-ng
    log
)

# 16 KB page-size support for Android 15+ devices with 16 KB kernels.
# NDK r27 and older default to 4 KB max-page-size; the bundled prebuilt
# libraries in jniLibs are aligned the same way (see AGENTS.md).
target_link_options(mithi_jni PRIVATE
    "-Wl,-z,max-page-size=16384"
    "-Wl,-z,common-page-size=16384"
)
