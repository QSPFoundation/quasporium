include(GenerateExportHeader)

FetchContent_GetProperties(qsp596-external SOURCE_DIR qsp596_src)
set(qsp596_java "${qsp596_src}/qsp/bindings/java")
set(qsp596_gen "${CMAKE_CURRENT_BINARY_DIR}/qsp596-gen")

foreach (file java_control.c com_libqsp_jni_QSPLib.h)
    file(READ "${qsp596_java}/${file}" content)
    string(REPLACE "Java_com_libqsp_jni_" "Java_com_libqsp596_jni_" content "${content}")
    string(REPLACE "com/libqsp/jni/" "com/libqsp596/jni/" content "${content}")
    file(CONFIGURE OUTPUT "${qsp596_gen}/${file}" CONTENT "${content}" @ONLY)
endforeach ()

set(qsp_VERSION "5.9.6")
set(QSP_GAMEMIN_VER "5.9.6")
configure_file("${qsp596_src}/qsp_config.h.cmakein" "${qsp596_gen}/qsp_config.h" @ONLY)

file(GLOB qsp596_core CONFIGURE_DEPENDS "${qsp596_src}/qsp/*.c")
add_library(qsp-596 SHARED
        ${qsp596_core}
        "${qsp596_java}/java_callbacks.c"
        "${qsp596_java}/java_files.c"
        "${qsp596_gen}/java_control.c"
)
generate_export_header(qsp-596
        BASE_NAME Qsp
        EXPORT_MACRO_NAME QSP_EXTERN
        EXPORT_FILE_NAME "${qsp596_gen}/qsp_export.h"
)
set_target_properties(qsp-596 PROPERTIES C_STANDARD 11)
target_compile_definitions(qsp-596 PRIVATE _UNICODE _JAVA)
target_include_directories(qsp-596 PRIVATE
        "${qsp596_gen}"
        "${qsp596_java}"
        "${qsp596_src}/qsp/bindings"
)
target_link_libraries(qsp-596 PRIVATE oniguruma::onig)
