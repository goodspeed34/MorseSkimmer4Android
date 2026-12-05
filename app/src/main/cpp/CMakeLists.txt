cmake_minimum_required(VERSION 3.22.1)
project(morseskimmer LANGUAGES C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

include(FetchContent)
set(THIRD_PARTY "${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party")
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(ENABLE_FLOAT ON CACHE BOOL "" FORCE)
set(DISABLE_FORTRAN ON CACHE BOOL "" FORCE)
FetchContent_Declare(fftw
    URL "${THIRD_PARTY}/fftw-3.3.10.tar.gz"
    URL_HASH SHA256=56c932549852cddcfafdab3820b0200c7742675be92179e59e6215b340e26467)
FetchContent_MakeAvailable(fftw)

set(MD "${THIRD_PARTY}/libmorsedec")
add_library(morsedec STATIC
    ${MD}/src/decoder.c ${MD}/src/frontend.c ${MD}/src/band.c
    ${MD}/src/signal.c ${MD}/src/parallel.c ${MD}/src/decode_compat.c
    ${MD}/src/wfst_decode.c ${MD}/src/statistics.c ${MD}/src/word.c
    ${MD}/src/message.c)
target_compile_definitions(morsedec PUBLIC MORSEDEC_STATIC)
target_include_directories(morsedec PUBLIC "${MD}/include" "${fftw_SOURCE_DIR}/api")
target_include_directories(morsedec SYSTEM PRIVATE "${MD}/third_party/simde")
target_link_libraries(morsedec PUBLIC fftw3f m)
target_compile_options(morsedec PRIVATE -O2)
target_compile_options(fftw3f PRIVATE -O2)

add_library(skimmer_engine STATIC engine.c)
target_link_libraries(skimmer_engine PUBLIC morsedec)
target_compile_options(skimmer_engine PRIVATE -Wall -Wextra -O2)

if(ANDROID)
    add_library(skimmer_jni SHARED jni_bridge.c)
    target_link_libraries(skimmer_jni PRIVATE skimmer_engine)
    target_compile_options(skimmer_jni PRIVATE -Wall -Wextra)
endif()
