cmake_minimum_required(VERSION 3.22.1)
project(tinyasr_jni CXX)

# Checkout of dkaraush/tinyasr, built with cargo-ndk (see .github/workflows/build.yml)
set(TINYASR_DIR ${CMAKE_SOURCE_DIR}/../../../../tinyasr)

add_library(tinyasr STATIC IMPORTED)
set_target_properties(tinyasr PROPERTIES
    IMPORTED_LOCATION ${TINYASR_DIR}/target/aarch64-linux-android/release/libtinyasr.a)

add_library(tinyasr_jni SHARED tinyasr_jni.cpp asr_core.cpp)
target_include_directories(tinyasr_jni PRIVATE ${TINYASR_DIR}/include)
target_link_libraries(tinyasr_jni tinyasr log dl m)
target_link_options(tinyasr_jni PRIVATE -Wl,-z,max-page-size=16384)
