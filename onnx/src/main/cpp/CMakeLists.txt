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
