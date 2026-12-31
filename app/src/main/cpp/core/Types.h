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

enum class CameraViewPreset : i32 {
    Perspective = 0,
    Top         = 1,
    Front       = 2,
    Side        = 3
};

enum class GizmoAxisLock : i32 {
    Free = 0,
    X    = 1,
    Y    = 2,
    Z    = 3
};

enum class TransformTool : i32 {
    Select    = 0,
    Translate = 1,
    Rotate    = 2,
    Scale     = 3
};

enum class RenderMode : i32 {
    Lit             = 0,
    Unlit           = 1,
    Wireframe       = 2,
    LitWire         = 3,
    DetailLighting  = 4,
    MaterialPreview = 5
};

enum class ShadowQuality : i32 {
    Off    = 0,
    Low    = 512,
    Medium = 1024,
    High   = 2048
};

enum class EntityType : i32 {
    Group                = 0,
    Cube                 = 1,
    Sphere               = 2,
    Plane                = 3,
    Cylinder             = 4,
    Cone                 = 5,
    CustomMesh           = 6,
    DirectionalLight     = 7,
    PointLight           = 8,
    SpotLight            = 9,
    SkinnedMesh          = 10,
    SkyAtmosphere        = 11,
    VolumetricCloud      = 12,
    ExponentialHeightFog = 13,
    SkyLight             = 14,
    PlayerStart          = 15,
    Capsule              = 16
};

inline bool IsEnvironmentEntityType(EntityType t) {
    return t == EntityType::SkyAtmosphere ||
           t == EntityType::VolumetricCloud ||
           t == EntityType::ExponentialHeightFog ||
           t == EntityType::SkyLight ||
           t == EntityType::PlayerStart;
}

struct SkyAtmosphereSettings {
    f32 zenithR = 0.13f;
    f32 zenithG = 0.35f;
    f32 zenithB = 0.74f;
    f32 horizonR = 0.48f;
    f32 horizonG = 0.67f;
    f32 horizonB = 0.89f;
    f32 rayleighScatter = 1.0f;
    f32 mieScatter = 0.95f;
    f32 sunDiscSize = 1.0f;
    f32 sunGlowIntensity = 1.35f;
};

struct VolumetricCloudSettings {
    f32 coverage = 0.52f;
    f32 density = 0.92f;
    f32 altitude = 1.80f;
    f32 cloudScale = 1.0f;
    f32 windSpeed = 0.016f;
};

struct HeightFogSettings {
    f32 colorR = 0.54f;
    f32 colorG = 0.71f;
    f32 colorB = 0.90f;
    f32 density = 0.0022f;
    f32 startDistance = 16.0f;
    f32 horizonFalloff = 0.42f;
};

struct WaterSettings {
    bool enabled = false;
    f32 levelY = -0.35f;
    f32 extent = 28.0f;
    f32 shallowR = 0.14f;
    f32 shallowG = 0.56f;
    f32 shallowB = 0.68f;
    f32 deepR = 0.04f;
    f32 deepG = 0.18f;
    f32 deepB = 0.34f;
    f32 opacity = 0.78f;
    f32 waveHeight = 0.08f;
    f32 waveSpeed = 1.1f;
    f32 reflectionStrength = 0.45f;
    bool collisionEnabled = true;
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
    bool activeCharCrouching  = false;
    i32 activeCharCameraMode  = 0;

    // ASTA 1.0 World, Water, Foliage & Exposure metrics
    u32 waterEnabled          = 0;
    u32 foliageInstanceCount  = 0;
    f32 exposureEV            = 0.0f;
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
