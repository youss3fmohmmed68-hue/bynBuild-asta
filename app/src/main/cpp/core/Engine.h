#pragma once

#include "animation/AnimationSystem.h"
#include "character/CharacterController.h"
#include "core/Timer.h"
#include "core/Types.h"
#include "physics/PhysicsWorld.h"
#include "renderer/Camera.h"
#include "renderer/Material.h"
#include "renderer/Renderer.h"
#include "scene/ComponentTypes.h"
#include "scene/Scene.h"
#include "vehicle/VehicleCamera.h"
#include "vehicle/VehicleController.h"
#include "vehicle/VehiclePhysics.h"
#include "world/FoliageSystem.h"
#include "world/TerrainSystem.h"
#include <atomic>
#include <mutex>
#include <string>
#include <vector>

namespace asta {

// ASTA ENGINE Core — Phase 2 orchestrator for PBR rendering, scene editor, lighting, materials, and lifecycle.
class Engine {
public:
    Engine();
    ~Engine();

    Engine(const Engine&) = delete;
    Engine& operator=(const Engine&) = delete;

    // Lifecycle
    bool Initialize();
    void OnSurfaceCreated();
    void OnSurfaceChanged(i32 width, i32 height);
    void OnSurfaceDestroyed();
    void OnDrawFrame();
    void OnPause();
    void OnResume();
    void OnDestroy();

    // Viewport input
    void OnTouchDrag(f32 deltaX, f32 deltaY);
    void OnTwoFingerPan(f32 deltaX, f32 deltaY);
    void OnPinchZoom(f32 scaleFactor);
    u32 OnTapSelect(f32 screenX, f32 screenY, bool additive = false);

    // Editor tools & viewport settings
    void SetProjectionMode(ProjectionMode mode);
    void SetCameraViewPreset(CameraViewPreset preset);
    void SetTransformTool(TransformTool tool);
    void SetGizmoAxisLock(GizmoAxisLock axis);
    void SetRenderMode(RenderMode mode);
    void SetShadowQuality(ShadowQuality quality);
    void SetGridVisible(bool visible);
    void SetAxesVisible(bool visible);
    void SetGizmosVisible(bool visible);
    void SetFrustumCullingEnabled(bool enabled);
    void SetBatchingEnabled(bool enabled);
    void SetSnapSettings(bool gridSnap, f32 gridSize, bool rotSnap, f32 rotDeg, bool scaleSnap, f32 scaleStep, bool localSpace);
    u32 ReleaseUnusedAssets();
    void FocusSelectedEntity();
    void ResetCamera();
    bool RecompileShaders();

    // Play / Pause / Stop preview mode
    void SetPlaying(bool playing);
    void SetSimPaused(bool paused);
    bool IsPlaying() const { return m_isPlaying; }
    bool IsSimPaused() const { return m_simPaused; }

    // Scene Entity CRUD & Multi-Selection
    u32 CreateEntity(const std::string& name, EntityType type, u32 parentId);
    bool DeleteEntity(u32 id);
    u32 DuplicateEntity(u32 id);
    u32 DeleteSelected();
    u32 DuplicateSelected();
    bool RenameEntity(u32 id, const std::string& name);
    bool ReparentEntity(u32 id, u32 newParentId);
    void SelectEntity(u32 id, bool additive = false);
    void ToggleSelectEntity(u32 id);
    void SetEntityVisible(u32 id, bool visible);
    void SetEntityLocked(u32 id, bool locked);
    void SetEntityTransform(u32 id, const Vec3& pos, const Vec3& rotDeg, const Vec3& scale);
    void SetEntityMaterial(u32 id, u32 materialId);
    void SetEntityShadows(u32 id, bool castShadows, bool receiveShadows);
    void SetEntityLight(u32 id, const Vec3& color, f32 intensity, f32 range, f32 innerCone, f32 outerCone, bool castShadows);
    void SetEntityAutoRotate(u32 id, bool autoRotate);
    void SetAmbientLighting(const Vec3& color, f32 intensity);
    void SetSkyAtmosphereSettings(const SkyAtmosphereSettings& settings);
    void SetVolumetricCloudSettings(const VolumetricCloudSettings& settings);
    void SetHeightFogSettings(const HeightFogSettings& settings);

    // Dynamic Component System (UE Workflow)
    bool AddComponent(u32 id, ComponentType comp);
    bool RemoveComponent(u32 id, ComponentType comp);
    void SetEntityCameraComponent(u32 id, bool enabled, f32 fovDeg, bool activePreview);
    void SetEntityAudioComponent(u32 id, bool enabled, const std::string& clipPath, f32 volume, bool loop, bool spatial3D, f32 maxDistance, bool playing);
    void SetEntityCharacterComponent(u32 id, bool enabled, f32 moveSpeed, f32 runMult, f32 jumpVel, bool followCam);
    void SetEntityCharacterSettings(
        u32 id,
        bool enabled,
        f32 moveSpeed,
        f32 runMult,
        f32 crouchSpeedMult,
        f32 jumpVel,
        f32 capsuleRadius,
        f32 capsuleHeight,
        f32 crouchHeight,
        f32 gravityScale,
        i32 cameraMode,
        bool cameraCollision,
        f32 followDistance,
        f32 followHeight
    );
    void SetEntityMovementComponent(u32 id, bool enabled, f32 linearSpeed, const Vec3& axis, f32 patrolAmp, const Vec3& rotDegPerSec);

    // Playable Character System
    u32 CreatePlayableCharacter(const std::string& name, u32 parentId);
    void SetCharacterTouchInput(f32 moveX, f32 moveY, bool sprint, bool jump, bool crouch = false);
    void SetCharacterKeyboardInput(bool forward, bool backward, bool left, bool right, bool sprint, bool jump, bool crouch = false);
    std::string RunCharacterSelfTests();

    // ASTA 0.4 Physics & World Controls
    void SetEntityPhysics(
        u32 id,
        bool enabled,
        f32 mass,
        bool gravityEnabled,
        bool isStatic,
        bool isKinematic,
        bool collisionEnabled,
        CollisionShape shape
    );
    void ApplyPhysicsImpulse(u32 id, const Vec3& impulse);
    void ApplyPhysicsForce(u32 id, const Vec3& force);
    std::string RaycastEntityDown(u32 id);
    void SetPhysicsDebugVisible(bool visible);
    void SetTerrainEnabled(bool enabled);
    std::string RunPhysicsSelfTests();

    // ASTA 0.5 Vehicle Physics & Driving Controls
    u32 CreateVehicleActor(const std::string& name, u32 parentId);
    bool AttachVehicleWheels(u32 id);
    void SetEntityVehicle(
        u32 id,
        bool enabled,
        f32 mass,
        f32 engineForce,
        f32 brakeForce,
        f32 maxSteerAngleDeg,
        f32 maxSpeedKmh,
        i32 gearCount,
        f32 wheelRadius,
        f32 suspensionStrength,
        f32 suspensionDamping
    );
    void SetVehicleTouchInput(f32 throttle, f32 brakeOrReverse, f32 steer, bool handbrake);
    void SetVehicleKeyboardInput(bool forward, bool backward, bool left, bool right, bool handbrake);
    bool ResetVehicle(u32 id);
    void SetVehicleCameraMode(VehicleCameraMode mode);
    void SetVehicleCameraConfig(f32 distance, f32 height, f32 smoothness);
    void SetVehicleDebugVisible(bool visible);
    void LoadVehicleValidationScene();
    std::string RunVehicleSelfTests();

    // ASTA 0.6 Advanced Animation & State Machine Controls
    u32 CreateSkinnedCharacter(const std::string& name, u32 parentId);
    u32 ImportSkeletalObjEntity(const std::string& name, const std::string& objSource);
    void SetEntityAnimation(
        u32 id,
        bool enabled,
        u32 skeletonId,
        u32 clipId,
        u32 secondaryClipId,
        f32 blendWeight,
        f32 playbackSpeed,
        bool playing,
        bool loop,
        bool useStateMachine,
        f32 stateSpeedParam,
        bool bindToVehicle
    );
    void TriggerEntityAnimationAction(u32 id);
    void SeekEntityAnimation(u32 id, f32 timeSec);
    u32 AddOrUpdateEntityKeyframe(u32 id, f32 timeSec, i32 interpMode);
    bool RemoveEntityKeyframe(u32 id, f32 timeSec);
    u32 CreateCustomAnimationClip(const std::string& pipeSerializedClip);
    void SetSkeletonDebugVisible(bool visible);
    void LoadAnimationValidationScene();
    std::string RunAnimationSelfTests();
    std::string GetAnimClipsStateString() const;
    std::string GetSkeletonStateString(u32 skeletonId) const;
    std::string GetEntityKeyframesString(u32 entityId) const;
    std::string GetAnimEventsString() const;

    // ASTA 0.9 Character Creator, Skeleton Editor, Anim Blueprint & Retargeting
    void SetEntitySelectedBone(u32 id, i32 boneIndex);
    bool SetEntityBoneOverride(
        u32 id, i32 boneIndex,
        const Vec3& posOffset, const Vec3& rotOffsetDeg, const Vec3& scaleMul
    );
    void ResetEntityBoneOverrides(u32 id);
    void SetEntityAnimStateMachineConfig(
        u32 id, f32 walkThresh, f32 runThresh, f32 transitionDur,
        bool allowJump, bool allowCrouch, i32 defaultState
    );
    u32 RegisterSkeletonFromPayload(const std::string& name, const std::string& pipePayload);
    std::string RetargetAnimationClip(
        u32 srcSkeletonId, u32 dstSkeletonId, u32 srcClipId,
        const std::string& newClipName, const std::string& boneMapPayload
    );
    std::string GetSkeletonsListString() const;

    // ASTA 1.0 Landscape Sculpting, Foliage, Water & Exposure
    bool ApplyTerrainBrush(f32 worldX, f32 worldZ, f32 radius, f32 strength, i32 mode, i32 paintLayer, bool pushUndo);
    bool TerrainUndo();
    bool TerrainRedo();
    void FlattenTerrain(f32 heightY);
    void ResetTerrainProcedural();
    std::string ExportTerrainCsv() const;
    bool ImportTerrainCsv(const std::string& csv);
    u32 PaintFoliageBrush(f32 cx, f32 cz, f32 radius, i32 count, i32 type, bool randRot, bool randScale, f32 minScale, f32 maxScale);
    u32 EraseFoliageBrush(f32 cx, f32 cz, f32 radius);
    void ClearFoliage();
    std::string ExportFoliageCsv() const;
    bool ImportFoliageCsv(const std::string& csv);
    u32 GetFoliageCount() const;
    void SetWaterSettings(const WaterSettings& settings);
    WaterSettings GetWaterSettings() const { return m_waterSettings; }
    void SetExposureEV(f32 ev);
    void FrameAllEntities();

    // Material & Texture CRUD
    u32 CreateMaterial(const std::string& name, const Vec3& baseColor, f32 metallic, f32 roughness);
    bool UpdateMaterial(
        u32 id,
        const Vec3& baseColor,
        f32 metallic,
        f32 roughness,
        f32 normalStrength,
        const Vec3& emissive,
        f32 uvTiling,
        bool useChecker,
        f32 alpha = 1.0f
    );
    bool AssignMaterialTexture(u32 materialId, u32 textureId, bool isNormalMap);
    bool AssignMaterialTextureSlot(u32 materialId, u32 textureId, i32 slot);
    bool SetMaterialPbrExtras(u32 materialId, f32 alphaCutoff, bool doubleSided);
    u32 RegisterBoneAnimationClip(const std::string& name, f32 durationSec, bool loop, const std::string& boneTracksPayload);
    u32 ImportGltfPartEntity(
        const std::string& name,
        u32 parentId,
        const std::string& objSource,
        bool isSkinned,
        u32 materialId,
        const Vec3& pos,
        const Vec3& rotDeg,
        const Vec3& scale,
        u32 skeletonId
    );
    bool BindVehicleWheelEntity(u32 vehicleId, i32 wheelIndex, u32 wheelEntityId);
    bool DeleteMaterial(u32 id);
    u32 UploadTextureRGBA(const std::string& name, const u8* rgba, i32 width, i32 height, bool isNormalMap);
    u32 ImportObjEntity(const std::string& name, const std::string& objSource);

    // Scene Reset / Snapshot replacement
    void ResetDefaultScene();
    void LoadValidationScene();
    void LoadPhysicsValidationScene();
    void LoadStressTestScene(i32 meshCount);
    void ClearScene();

    // Thread-safe snapshots for Kotlin UI
    EngineTelemetry GetTelemetry() const;
    std::string GetSceneStateString() const;
    std::string GetMaterialsStateString() const;
    std::string GetEnvironmentStateString() const;
    std::string GetDiagnosticsReport() const;
    std::string GetGpuRenderer() const;
    std::string GetGlVersion() const;
    u32 GetGlErrorCount() const { return m_renderer.GetGlErrorCount(); }
    u32 GetLastGlError() const { return m_renderer.GetLastGlError(); }
    u32 GetActiveTextureCount() const { return m_renderer.GetActiveTextureCount(); }
    EngineState GetState() const { return m_state.load(std::memory_order_acquire); }

private:
    std::atomic<EngineState> m_state{EngineState::Uninitialized};
    TransformTool m_transformTool = TransformTool::Select;
    GizmoAxisLock m_gizmoAxisLock = GizmoAxisLock::Free;
    bool m_showGizmos = true;
    bool m_isPlaying = false;
    bool m_simPaused = false;
    SnapSettings m_snapSettings{};
    Vec3 m_snapAccumPos{};
    Vec3 m_snapAccumRot{};
    f32 m_snapAccumScale = 0.0f;
    i32 m_viewportWidth = 1;
    i32 m_viewportHeight = 1;

    Timer m_timer;
    Camera m_camera;
    MaterialLibrary m_materials;
    Renderer m_renderer;
    Scene m_scene;
    PhysicsWorld m_physicsWorld;
    TerrainSystem m_terrain;
    FoliageSystem m_foliage;
    WaterSettings m_waterSettings{};
    f32 m_exposureEV = 0.0f;
    VehicleController m_vehicleController;
    VehiclePhysicsSystem m_vehiclePhysics;
    VehicleCamera m_vehicleCamera;
    AnimationSystem m_animationSystem;
    CharacterController m_characterController;

    mutable std::mutex m_telemetryMutex;
    EngineTelemetry m_latestTelemetry{};
    std::string m_gpuRenderer = "OpenGL ES 3.0";
    std::string m_glVersion = "OpenGL ES 3.0";
};

} // namespace asta
