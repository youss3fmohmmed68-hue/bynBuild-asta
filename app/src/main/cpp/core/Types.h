#pragma once

#include <cstdint>

namespace asta {

using u8  = std::uint8_t;
using u16 = std::uint16_t;
using u32 = std::uint32_t;
using u64 = std::uint64_t;
using i32 = std::int32_t;
using i64 = std::int64_t;
using f32 = float;
using f64 = double;

enum class EngineState : i32 {
    Uninitialized = 0,
    Initialized   = 1,
    Running       = 2,
    Paused        = 3,
    Destroyed     = 4
};

enum class ProjectionMode : i32 {
    Perspective  = 0,
    Orthographic = 1
};

enum class TransformTool : i32 {
    Select    = 0,
    Translate = 1,
    Rotate    = 2,
    Scale     = 3
};

enum class RenderMode : i32 {
    Lit       = 0,
    Unlit     = 1,
    Wireframe = 2,
    LitWire   = 3
};

enum class ShadowQuality : i32 {
    Off    = 0,
    Low    = 512,
    Medium = 1024,
    High   = 2048
};

enum class EntityType : i32 {
    Group            = 0,
    Cube             = 1,
    Sphere           = 2,
    Plane            = 3,
    Cylinder         = 4,
    Cone             = 5,
    CustomMesh       = 6,
    DirectionalLight = 7,
    PointLight       = 8,
    SpotLight        = 9
};

struct RenderStats {
    f32 fps            = 0.0f;
    f32 frameTimeMs    = 0.0f;
    u32 drawCalls      = 0;
    u32 triangleCount  = 0;
    u32 lineCount      = 0;
    u32 lightCount     = 0;
    u32 shadowMapSize  = 1024;
    i32 viewportWidth  = 0;
    i32 viewportHeight = 0;
    u32 selectedEntityId = 0;
    bool isPlaying     = false;
};

struct EngineTelemetry {
    EngineState state = EngineState::Uninitialized;
    RenderStats stats{};
    f32 cameraYawDeg   = 0.0f;
    f32 cameraPitchDeg = 0.0f;
    f32 cameraDistance = 0.0f;
    f32 selectedPosX   = 0.0f;
    f32 selectedPosY   = 0.0f;
    f32 selectedPosZ   = 0.0f;
    f32 selectedRotX   = 0.0f;
    f32 selectedRotY   = 0.0f;
    f32 selectedRotZ   = 0.0f;
    f32 selectedScaleX = 1.0f;
    f32 selectedScaleY = 1.0f;
    f32 selectedScaleZ = 1.0f;
};

} // namespace asta
