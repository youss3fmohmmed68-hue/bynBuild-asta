cmake_minimum_required(VERSION 3.22.1)
project(asta_engine VERSION 0.6.0 LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# Core native engine library (0.6: Advanced Animation, Vehicle Physics, Physics Core, Render Core)
add_library(
    asta_engine
    SHARED
    # Core subsystem
    core/Timer.cpp
    core/AssetManager.cpp
    core/Engine.cpp

    # Physics & World subsystems (0.4)
    physics/PhysicsWorld.cpp
    world/TerrainSystem.cpp
    world/FoliageSystem.cpp

    # Vehicle Physics & Driving subsystems (0.5)
    vehicle/VehicleController.cpp
    vehicle/VehicleCamera.cpp
    vehicle/VehiclePhysics.cpp

    # Advanced Animation & State Machine subsystems (0.6)
    animation/AnimationCore.cpp
    animation/AnimationController.cpp
    animation/AnimationSystem.cpp

    # Playable Character & Component subsystems (0.7 Prep)
    character/CharacterController.cpp

    # Renderer subsystem (OpenGL ES 3.0)
    renderer/Shader.cpp
    renderer/Texture.cpp
    renderer/Material.cpp
    renderer/ShadowMap.cpp
    renderer/Mesh.cpp
    renderer/Camera.cpp
    renderer/Renderer.cpp

    # Scene subsystem
    scene/Scene.cpp

    # Android JNI Platform Layer
    platform/JniBridge.cpp
)

target_include_directories(
    asta_engine
    PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
)

target_compile_options(
    asta_engine
    PRIVATE
    -Wall
    -Wextra
    -Wpedantic
    -Wno-unused-parameter
    -ffunction-sections
    -fdata-sections
    -fvisibility=hidden
)

# Ensure 16 KB ELF page-size alignment for modern Android devices (API 35+)
target_link_options(
    asta_engine
    PRIVATE
    -Wl,-z,max-page-size=16384
    -Wl,--gc-sections
)

find_library(LOG_LIB log REQUIRED)
find_library(EGL_LIB EGL REQUIRED)
find_library(GLESV3_LIB GLESv3 REQUIRED)
find_library(ANDROID_LIB android REQUIRED)

target_link_libraries(
    asta_engine
    PRIVATE
    ${LOG_LIB}
    ${EGL_LIB}
    ${GLESV3_LIB}
    ${ANDROID_LIB}
)
