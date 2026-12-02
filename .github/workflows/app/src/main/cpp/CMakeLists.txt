cmake_minimum_required(VERSION 3.22.1)
project("ff_pro_hack")

add_library( # Specifies the name of the library.
        ffhack

        # Sets the library as a shared library.
        SHARED

        # Provides a relative path to your source file(s).
        hack.cpp)

find_library( # Specifies the name of the NDK library that you want to access
        log-lib

        # Specifies the path of the library.
        log)

target_link_libraries( # Specifies the target library.
        ffhack

        # Links the libes.
        ${log-lib}
        GLESv2
        android)