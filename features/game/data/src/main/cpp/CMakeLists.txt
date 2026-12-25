cmake_minimum_required(VERSION 3.18 FATAL_ERROR)
project(qspbuild)

include(FetchContent)

FetchContent_Declare(oniguruma-custom
        GIT_REPOSITORY https://github.com/kkos/oniguruma.git
        GIT_TAG f95747b462de672b6f8dbdeb478245ddf061ca53
        GIT_PROGRESS true
)

FetchContent_Declare(qsplegacy-external
        GIT_REPOSITORY https://github.com/QSPFoundation/qsp-legacy.git
        GIT_TAG 02136ee3512a2cf695a7ba044f4ba7cde8513ebe
        GIT_PROGRESS true
        SUBBUILD_DIR "${CMAKE_CURRENT_BINARY_DIR}/qsplegacy-download"
        SOURCE_DIR "${CMAKE_CURRENT_BINARY_DIR}/qsplegacy-src"
        BINARY_DIR "${CMAKE_CURRENT_BINARY_DIR}/qsplegacy-build"
)
FetchContent_MakeAvailable(qsplegacy-external)

FetchContent_Declare(qsp-external
        GIT_REPOSITORY https://github.com/QSPFoundation/qsp.git
        GIT_TAG 65bb5119a6fd6a31de7e12e8a73bfe1d5f0dd174
        GIT_PROGRESS true
        SUBBUILD_DIR "${CMAKE_CURRENT_BINARY_DIR}/qsp-download"
        SOURCE_DIR "${CMAKE_CURRENT_BINARY_DIR}/qsp-src"
        BINARY_DIR "${CMAKE_CURRENT_BINARY_DIR}/qsp-build"
)
FetchContent_MakeAvailable(qsp-external)

FetchContent_Declare(qsp596-external
        GIT_REPOSITORY https://github.com/QSPFoundation/qsp.git
        GIT_TAG 247edb8e33f04737fb2f4b649b1721c7fadd6098
        GIT_PROGRESS true
        SUBBUILD_DIR "${CMAKE_CURRENT_BINARY_DIR}/qsp596-download"
        SOURCE_DIR "${CMAKE_CURRENT_BINARY_DIR}/qsp596-src"
        BINARY_DIR "${CMAKE_CURRENT_BINARY_DIR}/qsp596-build"
        SOURCE_SUBDIR do-not-add
)
FetchContent_MakeAvailable(qsp596-external)
include(qsp596.cmake)
