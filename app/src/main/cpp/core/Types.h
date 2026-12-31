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
    SpotLight        = 9,
    SkinnedMesh      = 10
};

enum class CollisionShape : i32 {
    Box    = 0,
    Sphere = 1,
    AABB   = 2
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

    // ASTA 0.3 Advanced Engine Core metrics
    u32 visibleObjects        = 0;
    u32 culledObjects         = 0;
    u32 batchCount            = 0;
    u32 instancedObjects      = 0;
    f32 cpuFrameTimeMs        = 0.0f;
    f32 gpuFrameTimeMs        = -1.0f; // -1 = unsupported or disjoint
    u32 gpuMemoryKb           = 0;
    u32 assetCacheHits        = 0;
    u32 dirtyTransformUpdates = 0;

    // ASTA 0.4 Physics & World metrics
    u32 physicsBodies       = 0;
    u32 activePhysicsBodies = 0;
    u32 collisionCount      = 0;
    u32 physicsSubsteps     = 0;
    f32 physicsStepMs       = 0.0f;
    u32 spatialCells        = 0;
    u32 terrainEnabled      = 0;

    // ASTA 0.5 Vehicle Physics metrics
    u32 vehicleCount        = 0;
    u32 activeVehicleId     = 0;
    f32 vehicleSpeedKmh     = 0.0f;
    i32 vehicleGear         = 1;
    f32 vehicleRpm          = 850.0f;
    f32 vehicleSteerDeg     = 0.0f;
    u32 vehicleGroundedWheels = 0;
    i32 vehicleCameraMode   = 0;
    f32 vehicleStepMs       = 0.0f;

    // ASTA 0.6 Advanced Animation metrics
    u32 animatedEntities    = 0;
    u32 skinnedMeshes       = 0;
    u32 animClipCount       = 0;
    u32 animSkeletonCount   = 0;
    u32 activeAnimBones     = 0;
    f32 animPlayheadSec     = 0.0f;
    f32 animDurationSec     = 1.0f;
    i32 animStateId         = 0;
    f32 animBlendWeight     = 0.0f;
    f32 animStepMs          = 0.0f;

    // Professional Editor Overhaul (UE Workflow + Character + Components)
    bool simPaused            = false;
    u32 multiSelectCount      = 0;
    f32 activeCharSpeed       = 0.0f;
    bool activeCharGrounded   = false;
    u32 cameraComponentCount  = 0;
    u32 audioComponentCount   = 0;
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
