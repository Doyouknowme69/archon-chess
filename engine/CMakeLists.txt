cmake_minimum_required(VERSION 3.18)
project(archon_engine LANGUAGES C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# Vendored MIT jdart1/Fathom Syzygy tablebase prober (separate C translation unit; thread-safe WDL).
add_library(fathom STATIC "${CMAKE_CURRENT_SOURCE_DIR}/third_party/fathom/tbprobe.c")
target_include_directories(fathom PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}/third_party/fathom")
target_compile_definitions(fathom PUBLIC TB_NO_HELPER_API)
if(MSVC)
    target_compile_options(fathom PRIVATE /O2 /w)
else()
    target_compile_options(fathom PRIVATE -w)
    if(ARCHON_BUILD_JNI OR CMAKE_BUILD_TYPE STREQUAL "Release" OR NOT CMAKE_BUILD_TYPE)
        target_compile_options(fathom PRIVATE -O3 -DNDEBUG)
    endif()
    if(CMAKE_SYSTEM_PROCESSOR MATCHES "aarch64|arm64|ARM64")
        target_compile_options(fathom PRIVATE -march=armv8-a)
    endif()
endif()

set(ARCHON_CORE_SOURCES
    "${CMAKE_CURRENT_SOURCE_DIR}/src/bitboard.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/zobrist.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/position.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/movegen.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/notation.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/perft.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/eval.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/nnue.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/datagen.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/tt.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/syzygy.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/experience.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/search.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/engine_api.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/uci.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/tests.cpp"
)

add_library(archon_core STATIC ${ARCHON_CORE_SOURCES})
target_include_directories(archon_core PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}/src")
target_link_libraries(archon_core PUBLIC fathom)

option(ARCHON_BUILD_CLI "Build standalone archon-cli binary" ON)
option(ARCHON_BUILD_JNI "Build Android JNI shared library libarchon.so" OFF)

if(MSVC)
    target_compile_options(archon_core PRIVATE /O2 /W4)
else()
    target_compile_options(archon_core PRIVATE -Wall -Wextra -Wpedantic)
    if(ARCHON_BUILD_JNI OR CMAKE_BUILD_TYPE STREQUAL "Release" OR NOT CMAKE_BUILD_TYPE)
        target_compile_options(archon_core PRIVATE -O3 -DNDEBUG)
    endif()
    if(CMAKE_SYSTEM_PROCESSOR MATCHES "aarch64|arm64|ARM64")
        target_compile_options(archon_core PRIVATE -march=armv8-a)
    endif()
endif()

find_package(Threads REQUIRED)
target_link_libraries(archon_core PUBLIC Threads::Threads)

if(ARCHON_BUILD_CLI)
    add_executable(archon-cli "${CMAKE_CURRENT_SOURCE_DIR}/src/main.cpp")
    target_link_libraries(archon-cli PRIVATE archon_core)
    target_compile_options(archon-cli PRIVATE -Wall -Wextra -Wpedantic)
    if(CMAKE_BUILD_TYPE STREQUAL "Release" OR NOT CMAKE_BUILD_TYPE)
        target_compile_options(archon-cli PRIVATE -O3 -DNDEBUG)
    endif()
    if(CMAKE_SYSTEM_PROCESSOR MATCHES "aarch64|arm64|ARM64")
        target_compile_options(archon-cli PRIVATE -march=armv8-a)
    endif()
endif()

if(ARCHON_BUILD_JNI)
    add_library(archon SHARED "${CMAKE_CURRENT_SOURCE_DIR}/src/jni_bridge.cpp")
    target_compile_definitions(archon PRIVATE ARCHON_BUILD_JNI=1)
    target_link_libraries(archon PRIVATE archon_core)
    if(NOT MSVC)
        target_compile_options(archon PRIVATE -O3 -DNDEBUG -Wall -Wextra)
        if(CMAKE_SYSTEM_PROCESSOR MATCHES "aarch64|arm64|ARM64")
            target_compile_options(archon PRIVATE -march=armv8-a)
        endif()
        if(ANDROID)
            target_link_options(archon PRIVATE "-Wl,-z,max-page-size=16384")
        endif()
    endif()
endif()
