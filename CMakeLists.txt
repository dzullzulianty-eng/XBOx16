cmake_minimum_required(VERSION 3.22.1)
project(ogx_native LANGUAGES CXX)

# Portable host tests validate Stage 2D policy modules and Stage 3A-3F CPU subsets
# without Android headers, NDK or GPU drivers.
option(OGX_BUILD_HOST_TESTS "Build portable OGX Stage 2D and Stage 3A-3F tests only" OFF)
if(OGX_BUILD_HOST_TESTS)
    enable_testing()
    add_executable(ogx_stage2d_tests
        graphics/performance/PerformanceController.cpp
        graphics/streaming/TextureUploadQueue.cpp
        tests/stage2d_performance_test.cpp
    )
    target_compile_features(ogx_stage2d_tests PRIVATE cxx_std_20)
    target_compile_options(ogx_stage2d_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
    add_test(NAME ogx_stage2d_performance COMMAND ogx_stage2d_tests)

    add_executable(ogx_stage3a_cpu_tests
        emulator/cpu/x86/GuestMemory.cpp
        emulator/cpu/x86/X87Fpu.cpp
        emulator/cpu/x86/X86Interpreter.cpp
        tests/stage3a_cpu_test.cpp
    )
    target_include_directories(ogx_stage3a_cpu_tests PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
    target_compile_features(ogx_stage3a_cpu_tests PRIVATE cxx_std_20)
    target_compile_options(ogx_stage3a_cpu_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
    add_test(NAME ogx_stage3a_x86_cpu COMMAND ogx_stage3a_cpu_tests)

    add_executable(ogx_stage3b_cpu_tests
        emulator/cpu/x86/GuestMemory.cpp
        emulator/cpu/x86/X87Fpu.cpp
        emulator/cpu/x86/X86Interpreter.cpp
        tests/stage3b_cpu_test.cpp
    )
    target_include_directories(ogx_stage3b_cpu_tests PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
    target_compile_features(ogx_stage3b_cpu_tests PRIVATE cxx_std_20)
    target_compile_options(ogx_stage3b_cpu_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
    add_test(NAME ogx_stage3b_x86_extended_integer COMMAND ogx_stage3b_cpu_tests)

    add_executable(ogx_stage3c_cpu_tests
        emulator/cpu/x86/GuestMemory.cpp
        emulator/cpu/x86/X87Fpu.cpp
        emulator/cpu/x86/X86Interpreter.cpp
        tests/stage3c_cpu_test.cpp
    )
    target_include_directories(ogx_stage3c_cpu_tests PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
    target_compile_features(ogx_stage3c_cpu_tests PRIVATE cxx_std_20)
    target_compile_options(ogx_stage3c_cpu_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
    add_test(NAME ogx_stage3c_x86_strings_rep COMMAND ogx_stage3c_cpu_tests)

    add_executable(ogx_stage3d_cpu_tests
        emulator/cpu/x86/GuestMemory.cpp
        emulator/cpu/x86/X87Fpu.cpp
        emulator/cpu/x86/X86Interpreter.cpp
        tests/stage3d_cpu_test.cpp
    )
    target_include_directories(ogx_stage3d_cpu_tests PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
    target_compile_features(ogx_stage3d_cpu_tests PRIVATE cxx_std_20)
    target_compile_options(ogx_stage3d_cpu_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
    add_test(NAME ogx_stage3d_x86_bit_conditional COMMAND ogx_stage3d_cpu_tests)

    add_executable(ogx_stage3e_x87_tests
        emulator/cpu/x86/GuestMemory.cpp
        emulator/cpu/x86/X87Fpu.cpp
        emulator/cpu/x86/X86Interpreter.cpp
        tests/stage3e_x87_test.cpp
    )
    target_include_directories(ogx_stage3e_x87_tests PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
    target_compile_features(ogx_stage3e_x87_tests PRIVATE cxx_std_20)
    target_compile_options(ogx_stage3e_x87_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
    add_test(NAME ogx_stage3e_x87_fpu COMMAND ogx_stage3e_x87_tests)

    add_executable(ogx_stage3f_x87_precision_tests
        emulator/cpu/x86/GuestMemory.cpp
        emulator/cpu/x86/X87Fpu.cpp
        emulator/cpu/x86/X86Interpreter.cpp
        tests/stage3f_x87_precision_test.cpp
    )
    target_include_directories(ogx_stage3f_x87_precision_tests PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
    target_compile_features(ogx_stage3f_x87_precision_tests PRIVATE cxx_std_20)
    target_compile_options(ogx_stage3f_x87_precision_tests PRIVATE -Wall -Wextra -Wpedantic -Werror)
    add_test(NAME ogx_stage3f_x87_precision_exceptions COMMAND ogx_stage3f_x87_precision_tests)
    return()
endif()

add_library(ogx_native SHARED
    native_bridge.cpp
    graphics/common/DiskCache.cpp
    graphics/performance/PerformanceController.cpp
    graphics/streaming/TextureUploadQueue.cpp
    graphics/opengl/OpenGLESRenderer.cpp
    graphics/opengl/OpenGLTextureManager.cpp
    graphics/vulkan/VulkanRenderer.cpp
    emulator/cpu/x86/GuestMemory.cpp
    emulator/cpu/x86/X87Fpu.cpp
    emulator/cpu/x86/X86Interpreter.cpp
)

target_compile_features(ogx_native PRIVATE cxx_std_20)
target_compile_definitions(ogx_native PRIVATE VK_USE_PLATFORM_ANDROID_KHR)
target_compile_options(ogx_native PRIVATE
    -Wall
    -Wextra
    -Wpedantic
    -Werror=return-type
)

find_library(log-lib log REQUIRED)
find_library(android-lib android REQUIRED)
find_library(egl-lib EGL REQUIRED)
find_library(gles3-lib GLESv3 REQUIRED)
find_library(vulkan-lib vulkan REQUIRED)

target_link_libraries(ogx_native
    ${log-lib}
    ${android-lib}
    ${egl-lib}
    ${gles3-lib}
    ${vulkan-lib}
)
