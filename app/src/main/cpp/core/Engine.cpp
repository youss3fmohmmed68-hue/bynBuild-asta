#include "core/Engine.h"
#include "core/Log.h"
#include <cmath>
#include <iomanip>
#include <sstream>

namespace asta {

Engine::Engine() {
    m_physicsWorld.SetVehiclePhysicsSystem(&m_vehiclePhysics, &m_vehicleController);
}

Engine::~Engine() {
    OnDestroy();
}

bool Engine::Initialize() {
    const EngineState current = m_state.load(std::memory_order_acquire);
    if (current == EngineState::Initialized ||
        current == EngineState::Running ||
        current == EngineState::Paused) {
        return true;
    }

    m_timer.Reset();
    m_camera.Reset();
    m_materials.BuildDefaults();
    m_terrain.Initialize(33, 14.0f, 1.65f);
    m_physicsWorld.Reset();
    m_vehiclePhysics.Reset();
    m_vehicleController.ClearInput();
    m_physicsWorld.SetVehiclePhysicsSystem(&m_vehiclePhysics, &m_vehicleController);
    m_animationSystem.InitializeDefaults(nullptr);
    m_scene.BuildDefaultEditorScene();
    m_animationSystem.Step(m_scene, 0.0f, false, nullptr);
    m_state.store(EngineState::Initialized, std::memory_order_release);

    ASTA_LOGI("ASTA ENGINE 0.6 Core initialized (Animation + Vehicle + Physics + World + Desktop Editor).");
    return true;
}

void Engine::OnSurfaceCreated() {
    const EngineState current = m_state.load(std::memory_order_acquire);
    if (current == EngineState::Uninitialized || current == EngineState::Destroyed) {
        Initialize();
    }

    if (!m_renderer.Initialize()) {
        ASTA_LOGE("ASTA ENGINE failed to initialize Phase 2 OpenGL ES 3.0 Renderer.");
        return;
    }

    if (m_animationSystem.GetSkeletons().empty()) {
        m_animationSystem.InitializeDefaults(&m_renderer.GetAssetManagerMutable());
    } else {
        for (const Skeleton& sk : m_animationSystem.GetSkeletons()) {
            m_renderer.GetAssetManagerMutable().RegisterSkeleton(
                sk.id, sk.name, sk.contentHash,
                static_cast<u64>(sk.bones.size() * sizeof(Bone) + 64), sk.id == 1
            );
        }
        for (const AnimationClip& cl : m_animationSystem.GetClips()) {
            m_renderer.GetAssetManagerMutable().RegisterAnimationClip(
                cl.id, cl.name, cl.contentHash,
                static_cast<u64>(cl.boneChannels.size() * sizeof(BoneChannel) + cl.objectTracks.size() * sizeof(ObjectTrack) + 128),
                cl.id <= 7
            );
        }
    }

    m_timer.Reset();
    {
        std::lock_guard<std::mutex> lock(m_telemetryMutex);
        m_gpuRenderer = m_renderer.GetGpuRenderer();
        m_glVersion = m_renderer.GetGlVersion();
    }

    m_state.store(EngineState::Running, std::memory_order_release);
    ASTA_LOGI("Surface ready -> Engine state: Running.");
}

void Engine::OnSurfaceChanged(i32 width, i32 height) {
    m_viewportWidth = (width > 0) ? width : 1;
    m_viewportHeight = (height > 0) ? height : 1;
    m_renderer.OnResize(m_viewportWidth, m_viewportHeight);
    m_camera.SetAspectRatio(static_cast<f32>(m_viewportWidth) / static_cast<f32>(m_viewportHeight));
}

void Engine::OnDrawFrame() {
    if (m_state.load(std::memory_order_acquire) != EngineState::Running || !m_renderer.IsReady()) {
        return;
    }

    m_timer.Tick();
    const f32 dt = m_timer.GetDeltaTime();
    m_scene.Update(dt, m_isPlaying);

    if (const Entity* sel = m_scene.GetSelectedEntity()) {
        if (sel->vehicle.enabled) {
            m_vehicleController.SetTargetVehicleId(sel->id);
        }
    }
    if (m_vehicleController.GetTargetVehicleId() != 0) {
        const Entity* target = m_scene.FindEntity(m_vehicleController.GetTargetVehicleId());
        if (!target || !target->vehicle.enabled) {
            m_vehicleController.SetTargetVehicleId(0);
        }
    }
    m_vehicleController.Update(dt);

    m_physicsWorld.Step(m_scene, &m_terrain, dt, m_isPlaying);
    m_animationSystem.Step(m_scene, dt, m_isPlaying, &m_vehiclePhysics.GetStats());
    m_scene.UpdateWorldTransforms();
    m_scene.RebuildSpatialIndex();

    if (m_isPlaying && m_vehicleCamera.GetMode() != VehicleCameraMode::EditorOrbit) {
        const u32 camVehId = m_vehiclePhysics.GetStats().activeVehicleEntityId;
        if (camVehId != 0) {
            m_vehicleCamera.Update(dt, m_scene, camVehId, m_camera);
        } else {
            m_camera.ClearDirectLookAt();
        }
    } else {
        m_camera.ClearDirectLookAt();
    }

    RenderStats stats{};
    m_renderer.RenderFrame(
        m_scene,
        m_camera,
        m_materials,
        m_transformTool,
        m_showGizmos,
        m_isPlaying,
        stats,
        &m_physicsWorld,
        &m_terrain,
        &m_vehiclePhysics,
        &m_animationSystem
    );
    stats.fps = m_timer.GetSmoothedFps();
    stats.frameTimeMs = m_timer.GetRawFrameTimeMs();

    const PhysicsStats& pStats = m_physicsWorld.GetStats();
    stats.physicsBodies = pStats.bodyCount;
    stats.activePhysicsBodies = pStats.activeDynamicBodies;
    stats.collisionCount = pStats.activeCollisions;
    stats.physicsSubsteps = pStats.substepsLastFrame;
    stats.physicsStepMs = pStats.physicsStepTimeMs;
    stats.spatialCells = std::max(pStats.spatialCellCount, m_scene.GetSpatialCellCount());
    stats.terrainEnabled = m_terrain.IsEnabled();

    const VehicleStats& vStats = m_vehiclePhysics.GetStats();
    stats.vehicleCount = vStats.vehicleCount;
    stats.activeVehicleId = vStats.activeVehicleEntityId;
    stats.vehicleSpeedKmh = vStats.speedKmh;
    stats.vehicleGear = vStats.currentGear;
    stats.vehicleRpm = vStats.engineRpm;
    stats.vehicleSteerDeg = vStats.steerAngleDeg;
    stats.vehicleGroundedWheels = vStats.groundedWheels;
    stats.vehicleCameraMode = static_cast<i32>(m_vehicleCamera.GetMode());
    stats.vehicleStepMs = vStats.vehicleStepMs;

    const AnimationStats& aStats = m_animationSystem.GetStats();
    stats.animatedEntities = aStats.animatedEntities;
    stats.skinnedMeshes = aStats.skinnedMeshes;
    stats.animClipCount = aStats.clipCount;
    stats.animSkeletonCount = aStats.skeletonCount;
    stats.activeAnimBones = aStats.activeBoneCount;
    stats.animPlayheadSec = aStats.playheadSec;
    stats.animDurationSec = aStats.clipDurationSec;
    stats.animStateId = aStats.stateId;
    stats.animBlendWeight = aStats.blendWeight;
    stats.animStepMs = aStats.animStepMs;

    const EngineState currentState = m_state.load(std::memory_order_acquire);
    const Entity* selected = m_scene.GetSelectedEntity();

    std::lock_guard<std::mutex> lock(m_telemetryMutex);
    m_latestTelemetry.state = currentState;
    m_latestTelemetry.stats = stats;
    m_latestTelemetry.cameraYawDeg = m_camera.GetYawDegrees();
    m_latestTelemetry.cameraPitchDeg = m_camera.GetPitchDegrees();
    m_latestTelemetry.cameraDistance = m_camera.GetDistance();
    if (selected != nullptr) {
        m_latestTelemetry.selectedPosX = selected->transform.position.x;
        m_latestTelemetry.selectedPosY = selected->transform.position.y;
        m_latestTelemetry.selectedPosZ = selected->transform.position.z;
        m_latestTelemetry.selectedRotX = selected->transform.rotationDeg.x;
        m_latestTelemetry.selectedRotY = selected->transform.rotationDeg.y;
        m_latestTelemetry.selectedRotZ = selected->transform.rotationDeg.z;
        m_latestTelemetry.selectedScaleX = selected->transform.scale.x;
        m_latestTelemetry.selectedScaleY = selected->transform.scale.y;
        m_latestTelemetry.selectedScaleZ = selected->transform.scale.z;
    }
}

void Engine::OnPause() {
    if (m_state.load(std::memory_order_acquire) == EngineState::Running) {
        m_state.store(EngineState::Paused, std::memory_order_release);
    }
}

void Engine::OnResume() {
    if (m_state.load(std::memory_order_acquire) == EngineState::Paused) {
        m_timer.Reset();
        m_state.store(EngineState::Running, std::memory_order_release);
    }
}

void Engine::OnDestroy() {
    if (m_state.load(std::memory_order_acquire) == EngineState::Destroyed) {
        return;
    }
    m_scene.Clear();
    m_materials.Clear();
    m_renderer.Shutdown();
    m_state.store(EngineState::Destroyed, std::memory_order_release);
}

void Engine::OnTouchDrag(f32 deltaX, f32 deltaY) {
    if (m_isPlaying) {
        constexpr f32 kOrbitSensitivity = 0.22f;
        if (m_vehicleCamera.GetMode() != VehicleCameraMode::EditorOrbit) {
            m_vehicleCamera.AddOrbitOffset(-deltaX * kOrbitSensitivity, deltaY * kOrbitSensitivity);
        } else {
            m_camera.Orbit(-deltaX * kOrbitSensitivity, deltaY * kOrbitSensitivity);
        }
        return;
    }
    if (m_transformTool == TransformTool::Select) {
        constexpr f32 kOrbitSensitivity = 0.22f;
        m_camera.Orbit(-deltaX * kOrbitSensitivity, deltaY * kOrbitSensitivity);
        return;
    }

    Entity* selected = m_scene.GetSelectedEntity();
    if (!selected || selected->type == EntityType::Group) {
        m_camera.Orbit(-deltaX * 0.22f, deltaY * 0.22f);
        return;
    }

    if (m_transformTool == TransformTool::Translate) {
        const f32 speed = m_camera.GetDistance() * 0.0018f;
        const Vec3 right = m_camera.GetRight();
        const Vec3 up = m_camera.GetUp();
        selected->transform.position += right * (deltaX * speed);
        selected->transform.position += up * (-deltaY * speed);
        m_scene.MarkTransformDirty(selected->id);
    } else if (m_transformTool == TransformTool::Rotate) {
        selected->transform.rotationDeg.y += deltaX * 0.35f;
        selected->transform.rotationDeg.x += deltaY * 0.35f;
        m_scene.MarkTransformDirty(selected->id);
    } else if (m_transformTool == TransformTool::Scale) {
        const f32 delta = (deltaX - deltaY) * 0.004f;
        selected->transform.scale.x = Clamp(selected->transform.scale.x + delta, 0.1f, 8.0f);
        selected->transform.scale.y = Clamp(selected->transform.scale.y + delta, 0.1f, 8.0f);
        selected->transform.scale.z = Clamp(selected->transform.scale.z + delta, 0.1f, 8.0f);
        m_scene.MarkTransformDirty(selected->id);
    }
}

void Engine::OnTwoFingerPan(f32 deltaX, f32 deltaY) {
    m_camera.Pan(deltaX, deltaY);
}

void Engine::OnPinchZoom(f32 scaleFactor) {
    if (m_isPlaying && m_vehicleCamera.GetMode() == VehicleCameraMode::ThirdPersonFollow && scaleFactor > 0.01f) {
        m_vehicleCamera.SetFollowDistance(m_vehicleCamera.GetFollowDistance() / scaleFactor);
        return;
    }
    m_camera.Zoom(scaleFactor);
}

u32 Engine::OnTapSelect(f32 screenX, f32 screenY) {
    if (m_isPlaying) return m_scene.GetSelectedEntityId();
    const f32 ndcX = (2.0f * screenX) / static_cast<f32>(m_viewportWidth) - 1.0f;
    const f32 ndcY = 1.0f - (2.0f * screenY) / static_cast<f32>(m_viewportHeight);
    const Ray ray = m_camera.ScreenPointToRay(ndcX, ndcY);
    const u32 hitId = m_scene.PickEntity(ray);
    if (hitId != 0) {
        m_scene.SetSelectedEntityId(hitId);
    }
    return hitId;
}

void Engine::SetProjectionMode(ProjectionMode mode) { m_camera.SetProjectionMode(mode); }
void Engine::SetTransformTool(TransformTool tool) { m_transformTool = tool; }
void Engine::SetRenderMode(RenderMode mode) { m_renderer.SetRenderMode(mode); }
void Engine::SetShadowQuality(ShadowQuality quality) { m_renderer.SetShadowQuality(quality); }
void Engine::SetGridVisible(bool visible) { m_renderer.SetGridVisible(visible); }
void Engine::SetAxesVisible(bool visible) { m_renderer.SetAxesVisible(visible); }
void Engine::SetGizmosVisible(bool visible) { m_showGizmos = visible; }
void Engine::SetFrustumCullingEnabled(bool enabled) { m_renderer.SetFrustumCullingEnabled(enabled); }
void Engine::SetBatchingEnabled(bool enabled) { m_renderer.SetBatchingEnabled(enabled); }
u32 Engine::ReleaseUnusedAssets() { return m_renderer.ReleaseUnusedAssets(m_scene, m_materials); }

void Engine::FocusSelectedEntity() {
    const Entity* sel = m_scene.GetSelectedEntity();
    if (sel && sel->type != EntityType::Group) {
        m_camera.FocusOn(m_scene.GetWorldMatrix(sel->id).GetTranslation(), 5.2f);
    } else {
        m_camera.Reset();
    }
}

void Engine::ResetCamera() { m_camera.Reset(); }
bool Engine::RecompileShaders() { return m_renderer.RecompileShaders(); }

void Engine::SetPlaying(bool playing) {
    if (playing == m_isPlaying) return;
    if (playing) {
        m_scene.SavePlaySnapshot();
        m_vehicleController.ClearInput();
        m_isPlaying = true;
        if (m_vehicleCamera.GetMode() != VehicleCameraMode::EditorOrbit) {
            m_vehiclePhysics.RefreshStats(m_scene, m_vehicleController.GetTargetVehicleId());
            const u32 camVehId = m_vehiclePhysics.GetStats().activeVehicleEntityId;
            if (camVehId != 0) {
                m_vehicleCamera.SnapToVehicle(m_scene, camVehId);
            }
        }
    } else {
        m_isPlaying = false;
        m_vehicleController.ClearInput();
        m_scene.RestorePlaySnapshot();
        m_physicsWorld.Reset();
        m_vehiclePhysics.Reset();
        m_vehiclePhysics.SyncVisualWheels(m_scene);
        m_animationSystem.Step(m_scene, 0.0f, false, nullptr);
        m_scene.UpdateWorldTransforms();
        m_camera.ClearDirectLookAt();
    }
}

u32 Engine::CreateEntity(const std::string& name, EntityType type, u32 parentId) {
    const u32 id = m_scene.CreateEntity(name, type, parentId);
    m_scene.SetSelectedEntityId(id);
    return id;
}

bool Engine::DeleteEntity(u32 id) { return m_scene.DeleteEntity(id); }
u32 Engine::DuplicateEntity(u32 id) { return m_scene.DuplicateEntity(id); }

bool Engine::RenameEntity(u32 id, const std::string& name) {
    Entity* e = m_scene.FindEntity(id);
    if (!e || name.empty()) return false;
    e->name = name;
    return true;
}

bool Engine::ReparentEntity(u32 id, u32 newParentId) { return m_scene.ReparentEntity(id, newParentId); }
void Engine::SelectEntity(u32 id) { m_scene.SetSelectedEntityId(id); }

void Engine::SetEntityVisible(u32 id, bool visible) {
    if (Entity* e = m_scene.FindEntity(id)) {
        e->visible = visible;
        m_scene.MarkTransformDirty(id);
    }
}

void Engine::SetEntityTransform(u32 id, const Vec3& pos, const Vec3& rotDeg, const Vec3& scale) {
    if (Entity* e = m_scene.FindEntity(id)) {
        e->transform.position = pos;
        e->transform.rotationDeg = rotDeg;
        e->transform.scale = {Clamp(scale.x, 0.05f, 20.0f), Clamp(scale.y, 0.05f, 20.0f), Clamp(scale.z, 0.05f, 20.0f)};
        m_scene.MarkTransformDirty(id);
    }
}

void Engine::SetEntityMaterial(u32 id, u32 materialId) {
    if (Entity* e = m_scene.FindEntity(id)) e->materialId = materialId;
}

void Engine::SetEntityShadows(u32 id, bool castShadows, bool receiveShadows) {
    if (Entity* e = m_scene.FindEntity(id)) {
        e->castShadows = castShadows;
        e->receiveShadows = receiveShadows;
    }
}

void Engine::SetEntityLight(u32 id, const Vec3& color, f32 intensity, f32 range, f32 innerCone, f32 outerCone, bool castShadows) {
    if (Entity* e = m_scene.FindEntity(id)) {
        e->light.color = color;
        e->light.intensity = Clamp(intensity, 0.0f, 30.0f);
        e->light.range = Clamp(range, 0.5f, 60.0f);
        e->light.innerConeDeg = Clamp(innerCone, 1.0f, 80.0f);
        e->light.outerConeDeg = Clamp(outerCone, e->light.innerConeDeg + 1.0f, 89.0f);
        e->light.castShadows = castShadows;
    }
}

void Engine::SetEntityAutoRotate(u32 id, bool autoRotate) {
    if (Entity* e = m_scene.FindEntity(id)) e->autoRotate = autoRotate;
}

void Engine::SetAmbientLighting(const Vec3& color, f32 intensity) {
    m_scene.SetAmbientColor(color);
    m_scene.SetAmbientIntensity(intensity);
}

void Engine::SetEntityPhysics(
    u32 id,
    bool enabled,
    f32 mass,
    bool gravityEnabled,
    bool isStatic,
    bool isKinematic,
    bool collisionEnabled,
    CollisionShape shape
) {
    Entity* e = m_scene.FindEntity(id);
    if (!e) return;
    e->physics.enabled = enabled;
    e->physics.mass = Clamp(mass, 0.05f, 10000.0f);
    e->physics.gravityEnabled = gravityEnabled;
    e->physics.isStatic = isStatic;
    e->physics.isKinematic = isKinematic;
    e->physics.collisionEnabled = collisionEnabled;
    e->physics.shape = shape;
    if (!enabled || isStatic || isKinematic) {
        e->physics.ResetDynamics();
    }
    if (isStatic) {
        e->physics.collisionLayer = CollisionLayers::StaticWorld;
    } else if (enabled) {
        e->physics.collisionLayer = CollisionLayers::DynamicBody;
    }
    PhysicsWorld::SyncMassAndDensity(*e);
}

void Engine::ApplyPhysicsImpulse(u32 id, const Vec3& impulse) {
    m_physicsWorld.ApplyImpulse(m_scene, id, impulse);
}

void Engine::ApplyPhysicsForce(u32 id, const Vec3& force) {
    m_physicsWorld.ApplyForce(m_scene, id, force);
}

std::string Engine::RaycastEntityDown(u32 id) {
    PhysicsRaycastHit hit{};
    m_scene.UpdateWorldTransforms();
    const bool ok = m_physicsWorld.DetectGround(m_scene, &m_terrain, id, hit);
    std::ostringstream ss;
    ss << std::fixed << std::setprecision(3);
    ss << (ok ? 1 : 0) << '|'
       << hit.distance << '|'
       << hit.position.x << '|' << hit.position.y << '|' << hit.position.z << '|'
       << hit.normal.x << '|' << hit.normal.y << '|' << hit.normal.z << '|'
       << hit.entityId << '|'
       << (hit.isGround ? 1 : 0);
    return ss.str();
}

void Engine::SetPhysicsDebugVisible(bool visible) {
    m_renderer.SetPhysicsDebugVisible(visible);
}

void Engine::SetTerrainEnabled(bool enabled) {
    m_terrain.SetEnabled(enabled);
    if (enabled) {
        m_renderer.MarkTerrainMeshDirty();
    }
}

std::string Engine::RunPhysicsSelfTests() {
    std::string report;
    PhysicsWorld::RunNativeSelfTests(report);
    return report;
}

u32 Engine::CreateVehicleActor(const std::string& name, u32 parentId) {
    const u32 id = m_scene.CreateVehicleActor(name, parentId);
    m_scene.SetSelectedEntityId(id);
    m_vehicleController.SetTargetVehicleId(id);
    m_vehiclePhysics.RefreshStats(m_scene, id);
    return id;
}

bool Engine::AttachVehicleWheels(u32 id) {
    Entity* e = m_scene.FindEntity(id);
    if (!e) return false;
    e->vehicle.enabled = true;
    e->vehicle.InitializeDefaultFourWheels();
    const bool ok = VehiclePhysicsSystem::AttachFourWheelMeshes(m_scene, id);
    m_vehiclePhysics.RefreshStats(m_scene, id);
    return ok;
}

void Engine::SetEntityVehicle(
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
) {
    Entity* e = m_scene.FindEntity(id);
    if (!e) return;

    const bool wasEnabled = e->vehicle.enabled;
    e->vehicle.enabled = enabled;
    e->vehicle.mass = Clamp(mass, 250.0f, 12000.0f);
    e->vehicle.engineForce = Clamp(engineForce, 500.0f, 40000.0f);
    e->vehicle.brakeForce = Clamp(brakeForce, 500.0f, 60000.0f);
    e->vehicle.maxSteerAngleDeg = Clamp(maxSteerAngleDeg, 5.0f, 55.0f);
    e->vehicle.maxSpeedKmh = Clamp(maxSpeedKmh, 15.0f, 320.0f);
    e->vehicle.gearCount = Clamp(gearCount, 3, 6);
    e->vehicle.wheelRadius = Clamp(wheelRadius, 0.16f, 1.25f);
    e->vehicle.suspensionStrength = Clamp(suspensionStrength, 500.0f, 150000.0f);
    e->vehicle.suspensionDamping = Clamp(suspensionDamping, 50.0f, 30000.0f);

    if (!wasEnabled && enabled) {
        if (e->vehicle.wheels[0].radius <= 0.01f) {
            e->vehicle.InitializeDefaultFourWheels();
        }
        e->physics.enabled = true;
        e->physics.isStatic = false;
        e->physics.isKinematic = false;
        e->physics.gravityEnabled = true;
        e->physics.collisionEnabled = true;
        e->physics.collisionLayer = CollisionLayers::DynamicBody;
    }

    if (enabled) {
        e->physics.mass = e->vehicle.mass;
        PhysicsWorld::SyncMassAndDensity(*e);
        e->vehicle.ApplySharedWheelParameters();
        m_vehiclePhysics.SyncVisualWheels(m_scene);
    }
    m_vehiclePhysics.RefreshStats(m_scene, id);
}

void Engine::SetVehicleTouchInput(f32 throttle, f32 brakeOrReverse, f32 steer, bool handbrake) {
    m_vehicleController.SetTouchInput(throttle, brakeOrReverse, steer, handbrake);
}

void Engine::SetVehicleKeyboardInput(bool forward, bool backward, bool left, bool right, bool handbrake) {
    m_vehicleController.SetKeyboardState(forward, backward, left, right, handbrake);
}

bool Engine::ResetVehicle(u32 id) {
    u32 targetId = id;
    if (targetId == 0) {
        m_vehiclePhysics.RefreshStats(m_scene, m_vehicleController.GetTargetVehicleId());
        targetId = m_vehiclePhysics.GetStats().activeVehicleEntityId;
    }
    return m_vehiclePhysics.ResetVehicle(m_scene, &m_terrain, targetId);
}

void Engine::SetVehicleCameraMode(VehicleCameraMode mode) {
    m_vehicleCamera.SetMode(mode);
    if (mode == VehicleCameraMode::EditorOrbit) {
        m_camera.ClearDirectLookAt();
    } else if (m_isPlaying) {
        m_vehiclePhysics.RefreshStats(m_scene, m_vehicleController.GetTargetVehicleId());
        const u32 camVehId = m_vehiclePhysics.GetStats().activeVehicleEntityId;
        if (camVehId != 0) {
            m_vehicleCamera.SnapToVehicle(m_scene, camVehId);
        }
    }
}

void Engine::SetVehicleCameraConfig(f32 distance, f32 height, f32 smoothness) {
    m_vehicleCamera.SetFollowDistance(distance);
    m_vehicleCamera.SetFollowHeight(height);
    m_vehicleCamera.SetSmoothness(smoothness);
}

void Engine::SetVehicleDebugVisible(bool visible) {
    m_renderer.SetVehicleDebugVisible(visible);
}

void Engine::LoadVehicleValidationScene() {
    m_isPlaying = false;
    m_vehicleController.ClearInput();
    m_physicsWorld.Reset();
    m_vehiclePhysics.Reset();
    m_materials.BuildDefaults();
    m_scene.BuildVehicleValidationScene();
    m_vehicleCamera.SetMode(VehicleCameraMode::ThirdPersonFollow);
    m_camera.ClearDirectLookAt();
    m_camera.Reset();
    m_camera.FocusOn({0.0f, 0.9f, 4.5f}, 8.5f);
    m_vehiclePhysics.RefreshStats(m_scene, m_scene.GetSelectedEntityId());
}

std::string Engine::RunVehicleSelfTests() {
    std::string report;
    VehiclePhysicsSystem::RunVehicleSelfTests(report);
    return report;
}

u32 Engine::CreateSkinnedCharacter(const std::string& name, u32 parentId) {
    const u32 id = m_scene.CreateSkinnedCharacterActor(name, parentId);
    m_animationSystem.Step(m_scene, 0.0f, false, nullptr);
    m_scene.SetSelectedEntityId(id);
    return id;
}

u32 Engine::ImportSkeletalObjEntity(const std::string& name, const std::string& objSource) {
    const u32 meshId = m_renderer.RegisterCustomSkeletalMesh(objSource);
    if (meshId == 0) return 0;
    const u32 entityId = m_scene.CreateSkinnedCharacterActor(name, 0);
    if (Entity* e = m_scene.FindEntity(entityId)) {
        e->customMeshId = meshId;
        e->transform.position = {0.0f, 0.0f, 0.0f};
        e->materialId = 1;
        e->anim.enabled = true;
        e->anim.skeletonId = 1;
        e->anim.useStateMachine = true;
        e->anim.playing = true;
    }
    m_animationSystem.Step(m_scene, 0.0f, false, nullptr);
    m_scene.SetSelectedEntityId(entityId);
    return entityId;
}

void Engine::SetEntityAnimation(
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
) {
    Entity* e = m_scene.FindEntity(id);
    if (!e) return;
    e->anim.enabled = enabled;
    e->anim.skeletonId = (e->type == EntityType::SkinnedMesh && skeletonId == 0) ? 1u : skeletonId;
    e->anim.clipId = clipId;
    e->anim.secondaryClipId = secondaryClipId;
    e->anim.blendWeight = Clamp(blendWeight, 0.0f, 1.0f);
    e->anim.playbackSpeed = Clamp(playbackSpeed, 0.1f, 4.0f);
    e->anim.playing = playing;
    e->anim.loop = loop;
    e->anim.useStateMachine = useStateMachine;
    e->anim.stateSpeedParam = Clamp(stateSpeedParam, 0.0f, 10.0f);
    e->anim.bindToVehicle = bindToVehicle;
    m_animationSystem.Step(m_scene, 0.0f, false, &m_vehiclePhysics.GetStats());
    m_scene.UpdateWorldTransforms();
}

void Engine::TriggerEntityAnimationAction(u32 id) {
    Entity* e = m_scene.FindEntity(id);
    if (!e) return;
    e->anim.enabled = true;
    e->anim.useStateMachine = true;
    e->anim.playing = true;
    e->anim.actionTrigger = true;
}

void Engine::SeekEntityAnimation(u32 id, f32 timeSec) {
    m_animationSystem.SeekEntityTime(m_scene, id, timeSec);
}

u32 Engine::AddOrUpdateEntityKeyframe(u32 id, f32 timeSec, i32 interpMode) {
    const AnimInterpMode mode = (interpMode == 1)
        ? AnimInterpMode::Step
        : (interpMode == 2 ? AnimInterpMode::Cubic : AnimInterpMode::Linear);
    return m_animationSystem.AddOrUpdateObjectKeyframe(m_scene, id, timeSec, mode);
}

bool Engine::RemoveEntityKeyframe(u32 id, f32 timeSec) {
    return m_animationSystem.RemoveObjectKeyframe(m_scene, id, timeSec);
}

u32 Engine::CreateCustomAnimationClip(const std::string& pipeSerializedClip) {
    u32 clipId = 0;
    if (m_animationSystem.CreateCustomClipFromPayload(pipeSerializedClip, clipId)) {
        return clipId;
    }
    return 0;
}

void Engine::SetSkeletonDebugVisible(bool visible) {
    m_renderer.SetSkeletonDebugVisible(visible);
}

void Engine::LoadAnimationValidationScene() {
    m_isPlaying = false;
    m_vehicleController.ClearInput();
    m_physicsWorld.Reset();
    m_vehiclePhysics.Reset();
    m_animationSystem.Reset();
    m_materials.BuildDefaults();
    m_scene.BuildAnimationValidationScene(m_animationSystem);
    m_renderer.SetSkeletonDebugVisible(true);
    m_camera.ClearDirectLookAt();
    m_camera.Reset();
    m_camera.FocusOn({0.2f, 1.0f, 0.4f}, 8.8f);
    m_vehiclePhysics.RefreshStats(m_scene, 0);
}

std::string Engine::RunAnimationSelfTests() {
    std::string report;
    AnimationSystem::RunAnimationSelfTests(report);
    return report;
}

std::string Engine::GetAnimClipsStateString() const {
    return m_animationSystem.GetClipsStateString();
}

std::string Engine::GetSkeletonStateString(u32 skeletonId) const {
    return m_animationSystem.GetSkeletonStateString(skeletonId);
}

std::string Engine::GetEntityKeyframesString(u32 entityId) const {
    return m_animationSystem.GetEntityKeyframesString(m_scene, entityId);
}

std::string Engine::GetAnimEventsString() const {
    return m_animationSystem.GetRecentEventsString();
}

u32 Engine::CreateMaterial(const std::string& name, const Vec3& baseColor, f32 metallic, f32 roughness) {
    return m_materials.CreateMaterial(name, baseColor, metallic, roughness);
}

bool Engine::UpdateMaterial(
    u32 id, const Vec3& baseColor, f32 metallic, f32 roughness, f32 normalStrength,
    const Vec3& emissive, f32 uvTiling, bool useChecker
) {
    MaterialAsset* m = m_materials.Find(id);
    if (!m) return false;
    m->baseColor = baseColor;
    m->metallic = Clamp(metallic, 0.0f, 1.0f);
    m->roughness = Clamp(roughness, 0.04f, 1.0f);
    m->normalStrength = Clamp(normalStrength, 0.0f, 2.5f);
    m->emissive = emissive;
    m->uvTiling = Clamp(uvTiling, 0.25f, 16.0f);
    m->useCheckerPattern = useChecker;
    return true;
}

bool Engine::AssignMaterialTexture(u32 materialId, u32 textureId, bool isNormalMap) {
    MaterialAsset* m = m_materials.Find(materialId);
    if (!m) return false;
    if (isNormalMap) {
        m->normalTextureId = textureId;
    } else {
        m->albedoTextureId = textureId;
    }
    return true;
}

bool Engine::DeleteMaterial(u32 id) {
    return m_materials.DeleteMaterial(id);
}

u32 Engine::UploadTextureRGBA(const std::string& name, const u8* rgba, i32 width, i32 height, bool isNormalMap) {
    return m_renderer.RegisterTextureRGBA(name, rgba, width, height, isNormalMap);
}

u32 Engine::ImportObjEntity(const std::string& name, const std::string& objSource) {
    const u32 meshId = m_renderer.RegisterCustomObjMesh(objSource);
    if (meshId == 0) return 0;
    const u32 entityId = m_scene.CreateEntity(name, EntityType::CustomMesh, 0);
    if (Entity* e = m_scene.FindEntity(entityId)) {
        e->customMeshId = meshId;
        e->transform.position = {0.0f, 0.9f, 0.0f};
        e->materialId = 1;
    }
    m_scene.SetSelectedEntityId(entityId);
    return entityId;
}

void Engine::ResetDefaultScene() {
    m_isPlaying = false;
    m_physicsWorld.Reset();
    m_materials.BuildDefaults();
    m_scene.BuildDefaultEditorScene();
    m_camera.Reset();
}

void Engine::LoadValidationScene() {
    m_isPlaying = false;
    m_physicsWorld.Reset();
    m_materials.BuildDefaults();
    const u32 normMatId = m_materials.CreateMaterial("M_ValidationBrick", {0.72f, 0.74f, 0.78f}, 0.25f, 0.45f);
    if (MaterialAsset* nm = m_materials.Find(normMatId)) {
        nm->normalTextureId = m_renderer.GetValidationNormalTextureId();
        nm->normalStrength = 1.6f;
        nm->uvTiling = 2.0f;
    }
    m_scene.BuildGraphicsValidationScene();
    m_camera.Reset();
    m_camera.FocusOn({0.0f, 0.85f, -0.35f}, 11.2f);
}

void Engine::LoadPhysicsValidationScene() {
    m_isPlaying = false;
    m_physicsWorld.Reset();
    m_materials.BuildDefaults();
    m_scene.BuildPhysicsValidationScene();
    m_renderer.SetPhysicsDebugVisible(true);
    m_camera.Reset();
    m_camera.FocusOn({0.0f, 1.15f, 0.0f}, 9.8f);
}

void Engine::LoadStressTestScene(i32 meshCount) {
    m_isPlaying = false;
    m_physicsWorld.Reset();
    m_materials.BuildDefaults();
    const u32 normMatId = m_materials.CreateMaterial("M_ValidationBrick", {0.72f, 0.74f, 0.78f}, 0.25f, 0.45f);
    if (MaterialAsset* nm = m_materials.Find(normMatId)) {
        nm->normalTextureId = m_renderer.GetValidationNormalTextureId();
        nm->normalStrength = 1.6f;
        nm->uvTiling = 2.0f;
    }
    m_scene.BuildStressTestScene(meshCount);
    const i32 safeCount = Clamp(meshCount, 1, 1500);
    const f32 dist = Clamp(std::sqrt(static_cast<f32>(safeCount)) * 2.15f + 6.0f, 10.0f, 32.0f);
    m_camera.Reset();
    m_camera.FocusOn({0.0f, 0.6f, 0.0f}, dist);
}

void Engine::ClearScene() {
    m_isPlaying = false;
    m_physicsWorld.Reset();
    m_scene.Clear();
}

EngineTelemetry Engine::GetTelemetry() const {
    std::lock_guard<std::mutex> lock(m_telemetryMutex);
    return m_latestTelemetry;
}

static std::string SanitizePipe(const std::string& s) {
    std::string out;
    out.reserve(s.size());
    for (char c : s) {
        if (c == '|' || c == '\n' || c == '\r') out.push_back('_');
        else out.push_back(c);
    }
    return out;
}

std::string Engine::GetSceneStateString() const {
    // Compact newline-separated pipe-delimited records (58 fields).
    // [0..25]: id|parentId|name|type|visible|castShadow|recvShadow|matId|autoRot|px|py|pz|rx|ry|rz|sx|sy|sz|lr|lg|lb|lint|lrange|linner|louter|lshadow
    // [26..34]: physEnabled|mass|density|gravityEnabled|isStatic|isKinematic|collisionEnabled|collisionShape|isGrounded
    // [35..45]: vehEnabled|vehMass|engineForce|brakeForce|maxSteerDeg|maxSpeedKmh|gearCount|wheelRadius|suspStrength|suspDamping|vehGear
    // [46..57]: animEnabled|skeletonId|clipId|secondaryClipId|blendWeight|playbackSpeed|animTimeSec|animPlaying|animLoop|useStateMachine|smSpeedParam|bindToVehicle
    std::ostringstream ss;
    ss << std::fixed << std::setprecision(3);
    for (const Entity& e : m_scene.GetEntities()) {
        ss << e.id << '|' << e.parentId << '|' << SanitizePipe(e.name) << '|'
           << static_cast<i32>(e.type) << '|' << (e.visible ? 1 : 0) << '|'
           << (e.castShadows ? 1 : 0) << '|' << (e.receiveShadows ? 1 : 0) << '|'
           << e.materialId << '|' << (e.autoRotate ? 1 : 0) << '|'
           << e.transform.position.x << '|' << e.transform.position.y << '|' << e.transform.position.z << '|'
           << e.transform.rotationDeg.x << '|' << e.transform.rotationDeg.y << '|' << e.transform.rotationDeg.z << '|'
           << e.transform.scale.x << '|' << e.transform.scale.y << '|' << e.transform.scale.z << '|'
           << e.light.color.x << '|' << e.light.color.y << '|' << e.light.color.z << '|'
           << e.light.intensity << '|' << e.light.range << '|'
           << e.light.innerConeDeg << '|' << e.light.outerConeDeg << '|'
           << (e.light.castShadows ? 1 : 0) << '|'
           << (e.physics.enabled ? 1 : 0) << '|'
           << e.physics.mass << '|'
           << e.physics.density << '|'
           << (e.physics.gravityEnabled ? 1 : 0) << '|'
           << (e.physics.isStatic ? 1 : 0) << '|'
           << (e.physics.isKinematic ? 1 : 0) << '|'
           << (e.physics.collisionEnabled ? 1 : 0) << '|'
           << static_cast<i32>(e.physics.shape) << '|'
           << (e.physics.isGrounded ? 1 : 0) << '|'
           << (e.vehicle.enabled ? 1 : 0) << '|'
           << e.vehicle.mass << '|'
           << e.vehicle.engineForce << '|'
           << e.vehicle.brakeForce << '|'
           << e.vehicle.maxSteerAngleDeg << '|'
           << e.vehicle.maxSpeedKmh << '|'
           << e.vehicle.gearCount << '|'
           << e.vehicle.wheelRadius << '|'
           << e.vehicle.suspensionStrength << '|'
           << e.vehicle.suspensionDamping << '|'
           << e.vehicle.currentGear << '|'
           << (e.anim.enabled ? 1 : 0) << '|'
           << e.anim.skeletonId << '|'
           << e.anim.clipId << '|'
           << e.anim.secondaryClipId << '|'
           << e.anim.blendWeight << '|'
           << e.anim.playbackSpeed << '|'
           << e.anim.timeSec << '|'
           << (e.anim.playing ? 1 : 0) << '|'
           << (e.anim.loop ? 1 : 0) << '|'
           << (e.anim.useStateMachine ? 1 : 0) << '|'
           << e.anim.stateSpeedParam << '|'
           << (e.anim.bindToVehicle ? 1 : 0) << '\n';
    }
    return ss.str();
}

std::string Engine::GetMaterialsStateString() const {
    // id|name|r|g|b|metallic|roughness|normalStr|er|eg|eb|albedoTexId|normalTexId|checker|uvTiling
    std::ostringstream ss;
    ss << std::fixed << std::setprecision(3);
    for (const MaterialAsset& m : m_materials.GetAll()) {
        ss << m.id << '|' << SanitizePipe(m.name) << '|'
           << m.baseColor.x << '|' << m.baseColor.y << '|' << m.baseColor.z << '|'
           << m.metallic << '|' << m.roughness << '|' << m.normalStrength << '|'
           << m.emissive.x << '|' << m.emissive.y << '|' << m.emissive.z << '|'
           << m.albedoTextureId << '|' << m.normalTextureId << '|'
           << (m.useCheckerPattern ? 1 : 0) << '|' << m.uvTiling << '\n';
    }
    return ss.str();
}

std::string Engine::GetDiagnosticsReport() const {
    const EngineState state = m_state.load(std::memory_order_acquire);
    const char* stateLabel = "Uninitialized";
    switch (state) {
        case EngineState::Initialized: stateLabel = "Initialized"; break;
        case EngineState::Running:     stateLabel = "Running"; break;
        case EngineState::Paused:      stateLabel = "Paused"; break;
        case EngineState::Destroyed:   stateLabel = "Destroyed"; break;
        default: break;
    }

    const u32 glErrCount = m_renderer.GetGlErrorCount();
    const u32 lastGlErr = m_renderer.GetLastGlError();
    const u32 texCount = m_renderer.GetActiveTextureCount();
    const u32 shadowRes = m_renderer.GetShadowMapResolution();
    const size_t entityCount = m_scene.GetEntities().size();
    const size_t materialCount = m_materials.GetAll().size();
    size_t dirLights = 0, pointLights = 0, spotLights = 0, meshActors = 0;
    for (const Entity& e : m_scene.GetEntities()) {
        if (e.type == EntityType::DirectionalLight) ++dirLights;
        else if (e.type == EntityType::PointLight) ++pointLights;
        else if (e.type == EntityType::SpotLight) ++spotLights;
        else if (e.type != EntityType::Group) ++meshActors;
    }

    const char* projLabel = (m_camera.GetProjectionMode() == ProjectionMode::Orthographic)
        ? "Orthographic"
        : "Perspective";

    const EngineTelemetry tel = GetTelemetry();
    const GpuMemorySnapshot mem = m_renderer.GetGpuMemorySnapshot();

    std::ostringstream ss;
    ss << std::fixed << std::setprecision(2);
    ss << "ASTA ENGINE 0.6 Native Graphics, Physics, Vehicle & Animation Diagnostics\n";
    ss << "--------------------------------------------------------------------------\n";
    ss << "Engine State: " << stateLabel << "\n";
    ss << "Renderer Ready: " << (m_renderer.IsReady() ? "YES" : "NO") << "\n";
    ss << "Viewport: " << m_viewportWidth << " x " << m_viewportHeight << "\n";
    ss << "GPU Vendor: " << m_renderer.GetGpuVendor() << "\n";
    ss << "GPU Renderer: " << m_renderer.GetGpuRenderer() << "\n";
    ss << "OpenGL ES Version: " << m_renderer.GetGlVersion() << "\n";
    ss << "GLSL ES Version: " << m_renderer.GetGlslVersion() << "\n";
    ss << "Shadow Map Resolution: " << shadowRes << " x " << shadowRes << "\n";
    ss << "Active Textures (GPU): " << texCount << "\n";
    ss << "Custom Meshes (GPU): " << m_renderer.GetCustomMeshCount() << "\n";
    ss << "Validation Normal Map ID: " << m_renderer.GetValidationNormalTextureId() << "\n";
    ss << "GL Error Count (sampled / 60 frames): " << glErrCount << "\n";
    ss << "Last GL Error: 0x" << std::hex << lastGlErr << std::dec
       << (lastGlErr == 0 ? " (GL_NO_ERROR)" : "") << "\n";
    ss << "Scene Actors: " << entityCount << " (Meshes: " << meshActors
       << ", Dir: " << dirLights << ", Point: " << pointLights
       << ", Spot: " << spotLights << ")\n";
    ss << "PBR Materials: " << materialCount << "\n";
    ss << "--- ASTA 0.3 Render Core ---\n";
    ss << "Frustum Culling: " << (m_renderer.IsFrustumCullingEnabled() ? "ON" : "OFF")
       << " | Visible: " << tel.stats.visibleObjects << " | Culled: " << tel.stats.culledObjects << "\n";
    ss << "Render Batching/Instancing: " << (m_renderer.IsBatchingEnabled() ? "ON" : "OFF")
       << " | Batches: " << tel.stats.batchCount << " | Instanced: " << tel.stats.instancedObjects << "\n";
    ss << "Draw Calls: " << tel.stats.drawCalls << " | Triangles: " << tel.stats.triangleCount << "\n";
    ss << "CPU Frame Time: " << tel.stats.cpuFrameTimeMs << " ms\n";
    ss << "GPU Timer Query (GL_EXT_disjoint_timer_query): "
       << (m_renderer.IsGpuTimingSupported() ? "SUPPORTED" : "UNSUPPORTED")
       << " | Last GPU Time: ";
    if (tel.stats.gpuFrameTimeMs >= 0.0f) {
        ss << tel.stats.gpuFrameTimeMs << " ms\n";
    } else {
        ss << "N/A\n";
    }
    ss << "Tracked GPU Memory: " << (mem.totalBytes / 1024ULL) << " KB"
       << " (Peak: " << (mem.peakBytes / 1024ULL) << " KB"
       << ", Meshes: " << (mem.meshBufferBytes / 1024ULL) << " KB"
       << ", Instances: " << (mem.instanceBufferBytes / 1024ULL) << " KB"
       << ", Textures: " << (mem.textureBytes / 1024ULL) << " KB"
       << ", ShadowMap: " << (mem.shadowMapBytes / 1024ULL) << " KB)\n";
    ss << "Live GL Objects Tracked: " << mem.liveGlObjects << "\n";
    ss << "Asset Cache Hits: " << m_renderer.GetAssetCacheHits() << "\n";
    ss << "Dirty Transform Updates (last frame): " << tel.stats.dirtyTransformUpdates << "\n";
    ss << "--- ASTA 0.4 Physics & World Systems ---\n";
    ss << "Gravity: (" << m_physicsWorld.GetGravity().x << ", "
       << m_physicsWorld.GetGravity().y << ", " << m_physicsWorld.GetGravity().z << ") m/s^2\n";
    ss << "Fixed Timestep: 60 Hz (16.67 ms) | Substeps (last frame): " << tel.stats.physicsSubsteps << "\n";
    ss << "Physics Bodies: " << tel.stats.physicsBodies << " (Dynamic: " << tel.stats.activePhysicsBodies
       << ") | Active Collisions: " << tel.stats.collisionCount << "\n";
    ss << "Physics Step Time: " << tel.stats.physicsStepMs << " ms\n";
    ss << "Spatial Grid Cells: " << tel.stats.spatialCells
       << " | Terrain Heightfield: " << (m_terrain.IsEnabled() ? "ON" : "OFF")
       << " | Physics Debug: " << (m_renderer.IsPhysicsDebugVisible() ? "ON" : "OFF") << "\n";
    ss << "--- ASTA 0.5 Vehicle & Driving Systems ---\n";
    ss << "Active Vehicles: " << tel.stats.vehicleCount
       << " | Active ID: " << tel.stats.activeVehicleId
       << " | Speed: " << tel.stats.vehicleSpeedKmh << " km/h\n";
    ss << "Gear: " << (tel.stats.vehicleGear < 0 ? "R" : std::to_string(tel.stats.vehicleGear))
       << " | RPM: " << tel.stats.vehicleRpm
       << " | Steer: " << tel.stats.vehicleSteerDeg << " deg"
       << " | Grounded Wheels: " << tel.stats.vehicleGroundedWheels << "/4\n";
    ss << "Vehicle Step Time: " << tel.stats.vehicleStepMs << " ms"
       << " | Vehicle Debug: " << (m_renderer.IsVehicleDebugVisible() ? "ON" : "OFF") << "\n";
    ss << "--- ASTA 0.6 Advanced Animation Systems ---\n";
    ss << "Animated Entities: " << tel.stats.animatedEntities
       << " | Skinned Meshes: " << tel.stats.skinnedMeshes
       << " | Active Bones: " << tel.stats.activeAnimBones << "\n";
    ss << "Registered Clips: " << tel.stats.animClipCount
       << " | Skeletons: " << tel.stats.animSkeletonCount
       << " | State Machine: " << AnimationController::StateName(static_cast<AnimStateId>(tel.stats.animStateId)) << "\n";
    ss << "Playhead: " << tel.stats.animPlayheadSec << " / " << tel.stats.animDurationSec << " s"
       << " | Blend Weight: " << tel.stats.animBlendWeight
       << " | Anim Step Time: " << tel.stats.animStepMs << " ms\n";
    ss << "Skeleton Debug Overlay: " << (m_renderer.IsSkeletonDebugVisible() ? "ON" : "OFF") << "\n";
    ss << "Camera: " << projLabel << " | Distance: " << m_camera.GetDistance()
       << " | Yaw: " << m_camera.GetYawDegrees() << " | Pitch: " << m_camera.GetPitchDegrees() << "\n";
    return ss.str();
}

std::string Engine::GetGpuRenderer() const {
    std::lock_guard<std::mutex> lock(m_telemetryMutex);
    return m_gpuRenderer;
}

std::string Engine::GetGlVersion() const {
    std::lock_guard<std::mutex> lock(m_telemetryMutex);
    return m_glVersion;
}

} // namespace asta
