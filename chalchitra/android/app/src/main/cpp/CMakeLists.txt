cmake_minimum_required(VERSION 3.22)
project(chalchitra_ai C CXX)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# LLAMA_DIR is passed in by app/build.gradle (see fetch-llama.sh)
if(ANDROID_ABI STREQUAL "arm64-v8a")
    set(GGML_SYSTEM_ARCH "ARM")
endif()
add_subdirectory(${LLAMA_DIR} llama EXCLUDE_FROM_ALL)

add_library(chalchitra_ai SHARED ai.cpp)
target_link_libraries(chalchitra_ai llama ggml log)
