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
    m_characterController.ClearInput();
    m_physicsWorld.SetVehiclePhysicsSystem(&m_vehiclePhysics, &m_vehicleController);
    m_animationSystem.InitializeDefaults(nullptr);
    m_scene.BuildDefaultEditorScene();
    m_animationSystem.Step(m_scene, 0.0f, false, nullptr);
    m_state.store(EngineState::Initialized, std::memory_order_release);

    ASTA_LOGI("ASTA ENGINE 0.6+ UE Overhaul Core initialized.");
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

void Engine::OnSurfaceDestroyed() {
    m_renderer.Shutdown();
    const EngineState current = m_state.load(std::memory_order_acquire);
    if (current == EngineState::Running || current == EngineState::Paused) {
        m_state.store(EngineState::Initialized, std::memory_order_release);
    }
    ASTA_LOGI("Surface destroyed -> GPU resources released cleanly.");
}

void Engine::OnDrawFrame() {
    if (m_state.load(std::memory_order_acquire) != EngineState::Running || !m_renderer.IsReady()) {
        return;
    }

    m_timer.Tick();
    const f32 dt = m_timer.GetDeltaTime();
    const bool activeSimulation = m_isPlaying && !m_simPaused;
    m_scene.Update(dt, activeSimulation);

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
    if (activeSimulation) {
        m_vehicleController.Update(dt);
    }

    m_physicsWorld.Step(m_scene, &m_terrain, dt, activeSimulation);
    m_characterController.Step(m_scene, m_physicsWorld, &m_terrain, dt, activeSimulation);
    m_animationSystem.Step(m_scene, dt, activeSimulation || !m_isPlaying, &m_vehiclePhysics.GetStats());
    m_scene.UpdateWorldTransforms();
    m_scene.RebuildSpatialIndex();

    if (m_isPlaying) {
        const u32 camVehId = (m_vehicleCamera.GetMode() != VehicleCameraMode::EditorOrbit)
            ? m_vehiclePhysics.GetStats().activeVehicleEntityId
            : 0u;
        if (camVehId != 0) {
            m_vehicleCamera.Update(dt, m_scene, camVehId, m_camera);
        } else if (!m_characterController.UpdateFollowCamera(m_scene, m_physicsWorld, &m_terrain, m_camera, dt)) {
            if (!m_characterController.UpdatePreviewCamera(m_scene, m_camera)) {
                m_camera.ClearDirectLookAt();
            }
        }
    } else if (!m_characterController.UpdatePreviewCamera(m_scene, m_camera)) {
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
        &m_animationSystem,
        dt,
        m_gizmoAxisLock,
        &m_foliage,
        &m_waterSettings,
        m_exposureEV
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

    const CharacterStats& cStats = m_characterController.GetStats();
    stats.simPaused = m_simPaused;
    const u32 selCount = static_cast<u32>(m_scene.GetSelectedIds().size());
    stats.multiSelectCount = (selCount > 0) ? selCount : (m_scene.GetSelectedEntityId() != 0 ? 1u : 0u);
    stats.activeCharSpeed = cStats.speed;
    stats.activeCharGrounded = cStats.grounded;
    stats.cameraComponentCount = cStats.cameraComponentCount;
    stats.audioComponentCount = cStats.audioComponentCount;
    stats.activeCharCrouching = cStats.crouching;
    stats.activeCharCameraMode = cStats.cameraMode;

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
        if (m_vehiclePhysics.GetStats().activeVehicleEntityId != 0 &&
            m_vehicleCamera.GetMode() != VehicleCameraMode::EditorOrbit) {
            m_vehicleCamera.AddOrbitOffset(-deltaX * kOrbitSensitivity, deltaY * kOrbitSensitivity);
        } else if (m_characterController.GetStats().activeCharacterId != 0) {
            m_characterController.AddCameraOrbitOffset(-deltaX * kOrbitSensitivity, deltaY * kOrbitSensitivity);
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

    std::vector<u32> targets = m_scene.GetSelectedIds();
    if (targets.empty() && m_scene.GetSelectedEntityId() != 0) {
        targets.push_back(m_scene.GetSelectedEntityId());
    }
    Entity* primary = m_scene.GetSelectedEntity();
    if (targets.empty() || !primary || (primary->type == EntityType::Group && !primary->hasStaticMeshComponent && !primary->camera.enabled && !primary->audio.enabled && !primary->hasLightComponent)) {
        m_camera.Orbit(-deltaX * 0.22f, deltaY * 0.22f);
        return;
    }

    std::vector<Entity*> unlockedTargets;
    unlockedTargets.reserve(targets.size());
    for (u32 id : targets) {
        if (Entity* e = m_scene.FindEntity(id)) {
            if (!e->locked) {
                unlockedTargets.push_back(e);
            }
        }
    }
    if (unlockedTargets.empty()) {
        return;
    }

    auto quantize = [](f32& accum, f32 step) -> f32 {
        if (step <= 0.0001f) {
            const f32 out = accum;
            accum = 0.0f;
            return out;
        }
        const f32 steps = std::trunc(accum / step);
        if (std::fabs(steps) >= 1.0f) {
            const f32 snapped = steps * step;
            accum -= snapped;
            return snapped;
        }
        return 0.0f;
    };

    if (m_transformTool == TransformTool::Translate) {
        const f32 speed = m_camera.GetDistance() * 0.0018f;
        Vec3 moveDelta{};
        if (m_gizmoAxisLock == GizmoAxisLock::Free) {
            Vec3 right = m_camera.GetRight();
            Vec3 up = m_camera.GetUp();
            if (m_snapSettings.localSpace) {
                const f32 yawRad = Radians(primary->transform.rotationDeg.y);
                right = {std::cos(yawRad), 0.0f, -std::sin(yawRad)};
                up = {0.0f, 1.0f, 0.0f};
            }
            moveDelta = right * (deltaX * speed) + up * (-deltaY * speed);
        } else {
            Vec3 axis{1.0f, 0.0f, 0.0f};
            if (m_gizmoAxisLock == GizmoAxisLock::Y) axis = {0.0f, 1.0f, 0.0f};
            else if (m_gizmoAxisLock == GizmoAxisLock::Z) axis = {0.0f, 0.0f, 1.0f};

            if (m_snapSettings.localSpace && m_gizmoAxisLock != GizmoAxisLock::Y) {
                const f32 yawRad = Radians(primary->transform.rotationDeg.y);
                axis = (m_gizmoAxisLock == GizmoAxisLock::X)
                    ? Vec3{std::cos(yawRad), 0.0f, -std::sin(yawRad)}
                    : Vec3{std::sin(yawRad), 0.0f, std::cos(yawRad)};
            }

            f32 signedDrag = 0.0f;
            if (m_gizmoAxisLock == GizmoAxisLock::Y) {
                signedDrag = -deltaY;
            } else {
                const Vec3 camR = m_camera.GetRight();
                const Vec3 camU = m_camera.GetUp();
                const f32 projX = Vec3::Dot(axis, camR);
                const f32 projY = Vec3::Dot(axis, camU);
                if (std::fabs(projX) + std::fabs(projY) > 0.15f) {
                    signedDrag = deltaX * projX + (-deltaY) * projY;
                } else {
                    signedDrag = deltaX - deltaY;
                }
            }
            moveDelta = axis * (signedDrag * speed);
        }
        if (m_snapSettings.gridSnapEnabled) {
            m_snapAccumPos += moveDelta;
            const f32 gs = Clamp(m_snapSettings.gridSnapSize, 0.05f, 10.0f);
            moveDelta = {
                quantize(m_snapAccumPos.x, gs),
                quantize(m_snapAccumPos.y, gs),
                quantize(m_snapAccumPos.z, gs)
            };
        }
        if (moveDelta.LengthSq() > 0.0f) {
            for (Entity* e : unlockedTargets) {
                e->transform.position += moveDelta;
                if (m_snapSettings.gridSnapEnabled) {
                    const f32 gs = Clamp(m_snapSettings.gridSnapSize, 0.05f, 10.0f);
                    e->transform.position.x = std::round(e->transform.position.x / gs) * gs;
                    e->transform.position.y = std::round(e->transform.position.y / gs) * gs;
                    e->transform.position.z = std::round(e->transform.position.z / gs) * gs;
                }
                m_scene.MarkTransformDirty(e->id);
            }
        }
    } else if (m_transformTool == TransformTool::Rotate) {
        Vec3 rotDelta{};
        if (m_gizmoAxisLock == GizmoAxisLock::X) {
            rotDelta = {(deltaX - deltaY) * 0.4f, 0.0f, 0.0f};
        } else if (m_gizmoAxisLock == GizmoAxisLock::Y) {
            rotDelta = {0.0f, deltaX * 0.4f, 0.0f};
        } else if (m_gizmoAxisLock == GizmoAxisLock::Z) {
            rotDelta = {0.0f, 0.0f, deltaX * 0.4f};
        } else {
            rotDelta = {deltaY * 0.35f, deltaX * 0.35f, 0.0f};
        }
        if (m_snapSettings.rotSnapEnabled) {
            m_snapAccumRot += rotDelta;
            const f32 rs = Clamp(m_snapSettings.rotSnapDeg, 1.0f, 90.0f);
            rotDelta = {
                quantize(m_snapAccumRot.x, rs),
                quantize(m_snapAccumRot.y, rs),
                quantize(m_snapAccumRot.z, rs)
            };
        }
        if (rotDelta.LengthSq() > 0.0f) {
            for (Entity* e : unlockedTargets) {
                e->transform.rotationDeg += rotDelta;
                if (m_snapSettings.rotSnapEnabled) {
                    const f32 rs = Clamp(m_snapSettings.rotSnapDeg, 1.0f, 90.0f);
                    e->transform.rotationDeg.x = std::round(e->transform.rotationDeg.x / rs) * rs;
                    e->transform.rotationDeg.y = std::round(e->transform.rotationDeg.y / rs) * rs;
                    e->transform.rotationDeg.z = std::round(e->transform.rotationDeg.z / rs) * rs;
                }
                m_scene.MarkTransformDirty(e->id);
            }
        }
    } else if (m_transformTool == TransformTool::Scale) {
        f32 delta = (deltaX - deltaY) * 0.004f;
        if (m_snapSettings.scaleSnapEnabled) {
            m_snapAccumScale += delta;
            const f32 ss = Clamp(m_snapSettings.scaleSnapStep, 0.05f, 2.0f);
            delta = quantize(m_snapAccumScale, ss);
        }
        if (std::fabs(delta) > 0.0f) {
            for (Entity* e : unlockedTargets) {
                if (m_gizmoAxisLock == GizmoAxisLock::Free || m_gizmoAxisLock == GizmoAxisLock::X) {
                    e->transform.scale.x = Clamp(e->transform.scale.x + delta, 0.05f, 200.0f);
                }
                if (m_gizmoAxisLock == GizmoAxisLock::Free || m_gizmoAxisLock == GizmoAxisLock::Y) {
                    e->transform.scale.y = Clamp(e->transform.scale.y + delta, 0.05f, 200.0f);
                }
                if (m_gizmoAxisLock == GizmoAxisLock::Free || m_gizmoAxisLock == GizmoAxisLock::Z) {
                    e->transform.scale.z = Clamp(e->transform.scale.z + delta, 0.05f, 200.0f);
                }
                m_scene.MarkTransformDirty(e->id);
            }
        }
    }
}

void Engine::OnTwoFingerPan(f32 deltaX, f32 deltaY) {
    m_camera.Pan(deltaX, deltaY);
}

void Engine::OnPinchZoom(f32 scaleFactor) {
    if (m_isPlaying && m_vehiclePhysics.GetStats().activeVehicleEntityId != 0 &&
        m_vehicleCamera.GetMode() == VehicleCameraMode::ThirdPersonFollow && scaleFactor > 0.01f) {
        m_vehicleCamera.SetFollowDistance(m_vehicleCamera.GetFollowDistance() / scaleFactor);
        return;
    }
    if (m_isPlaying && m_characterController.GetStats().activeCharacterId != 0 && scaleFactor > 0.01f) {
        m_characterController.AdjustFollowDistance(scaleFactor);
        return;
    }
    m_camera.Zoom(scaleFactor);
}

u32 Engine::OnTapSelect(f32 screenX, f32 screenY, bool additive) {
    if (m_isPlaying) return m_scene.GetSelectedEntityId();
    const f32 ndcX = (2.0f * screenX) / static_cast<f32>(m_viewportWidth) - 1.0f;
    const f32 ndcY = 1.0f - (2.0f * screenY) / static_cast<f32>(m_viewportHeight);
    const Ray ray = m_camera.ScreenPointToRay(ndcX, ndcY);
    const u32 hitId = m_scene.PickEntity(ray);
    if (hitId != 0) {
        if (additive) {
            m_scene.ToggleSelectEntity(hitId);
        } else {
            m_scene.SetSelectedEntityId(hitId, false);
        }
    } else if (!additive) {
        m_scene.ClearSelection();
    }
    return hitId;
}

void Engine::SetProjectionMode(ProjectionMode mode) { m_camera.SetProjectionMode(mode); }
void Engine::SetCameraViewPreset(CameraViewPreset preset) { m_camera.SetViewPreset(preset); }
void Engine::SetTransformTool(TransformTool tool) {
    m_transformTool = tool;
    m_snapAccumPos = {};
    m_snapAccumRot = {};
    m_snapAccumScale = 0.0f;
}
void Engine::SetGizmoAxisLock(GizmoAxisLock axis) {
    m_gizmoAxisLock = axis;
    m_snapAccumPos = {};
    m_snapAccumRot = {};
    m_snapAccumScale = 0.0f;
}
void Engine::SetRenderMode(RenderMode mode) { m_renderer.SetRenderMode(mode); }
void Engine::SetShadowQuality(ShadowQuality quality) { m_renderer.SetShadowQuality(quality); }
void Engine::SetGridVisible(bool visible) { m_renderer.SetGridVisible(visible); }
void Engine::SetAxesVisible(bool visible) { m_renderer.SetAxesVisible(visible); }
void Engine::SetGizmosVisible(bool visible) { m_showGizmos = visible; }
void Engine::SetFrustumCullingEnabled(bool enabled) { m_renderer.SetFrustumCullingEnabled(enabled); }
void Engine::SetBatchingEnabled(bool enabled) { m_renderer.SetBatchingEnabled(enabled); }
void Engine::SetSnapSettings(bool gridSnap, f32 gridSize, bool rotSnap, f32 rotDeg, bool scaleSnap, f32 scaleStep, bool localSpace) {
    m_snapSettings.gridSnapEnabled = gridSnap;
    m_snapSettings.gridSnapSize = Clamp(gridSize, 0.05f, 10.0f);
    m_snapSettings.rotSnapEnabled = rotSnap;
    m_snapSettings.rotSnapDeg = Clamp(rotDeg, 1.0f, 90.0f);
    m_snapSettings.scaleSnapEnabled = scaleSnap;
    m_snapSettings.scaleSnapStep = Clamp(scaleStep, 0.05f, 2.0f);
    m_snapSettings.localSpace = localSpace;
}
u32 Engine::ReleaseUnusedAssets() { return m_renderer.ReleaseUnusedAssets(m_scene, m_materials); }

void Engine::FocusSelectedEntity() {
    const auto& selIds = m_scene.GetSelectedIds();
    if (selIds.size() > 1) {
        Vec3 avg{};
        i32 count = 0;
        for (u32 id : selIds) {
            if (const Entity* e = m_scene.FindEntity(id)) {
                avg += m_scene.GetWorldMatrix(e->id).GetTranslation();
                ++count;
            }
        }
        if (count > 0) {
            m_camera.FocusOn(avg * (1.0f / static_cast<f32>(count)), 6.2f);
            return;
        }
    }
    const Entity* sel = m_scene.GetSelectedEntity();
    if (sel && (sel->type != EntityType::Group || sel->hasStaticMeshComponent || sel->camera.enabled || sel->audio.enabled)) {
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
        m_characterController.ClearInput();
        m_simPaused = false;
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
        m_simPaused = false;
        m_vehicleController.ClearInput();
        m_characterController.ClearInput();
        m_scene.RestorePlaySnapshot();
        m_physicsWorld.Reset();
        m_vehiclePhysics.Reset();
        m_vehiclePhysics.SyncVisualWheels(m_scene);
        m_animationSystem.Step(m_scene, 0.0f, false, nullptr);
        m_scene.UpdateWorldTransforms();
        m_camera.ClearDirectLookAt();
    }
}

void Engine::SetSimPaused(bool paused) {
    if (!m_isPlaying) {
        m_simPaused = false;
        return;
    }
    m_simPaused = paused;
}

u32 Engine::CreateEntity(const std::string& name, EntityType type, u32 parentId) {
    const u32 id = m_scene.CreateEntity(name, type, parentId);
    m_scene.SetSelectedEntityId(id, false);
    return id;
}

bool Engine::DeleteEntity(u32 id) { return m_scene.DeleteEntity(id); }
u32 Engine::DuplicateEntity(u32 id) { return m_scene.DuplicateEntity(id); }
u32 Engine::DeleteSelected() { return m_scene.DeleteSelectedEntities(); }
u32 Engine::DuplicateSelected() { return m_scene.DuplicateSelectedEntities(); }

bool Engine::RenameEntity(u32 id, const std::string& name) {
    Entity* e = m_scene.FindEntity(id);
    if (!e || name.empty()) return false;
    e->name = name;
    return true;
}

bool Engine::ReparentEntity(u32 id, u32 newParentId) { return m_scene.ReparentEntity(id, newParentId); }
void Engine::SelectEntity(u32 id, bool additive) { m_scene.SetSelectedEntityId(id, additive); }
void Engine::ToggleSelectEntity(u32 id) { m_scene.ToggleSelectEntity(id); }

void Engine::SetEntityVisible(u32 id, bool visible) {
    if (Entity* e = m_scene.FindEntity(id)) {
        e->visible = visible;
        m_scene.MarkTransformDirty(id);
    }
}

void Engine::SetEntityLocked(u32 id, bool locked) {
    if (Entity* e = m_scene.FindEntity(id)) {
        e->locked = locked;
    }
}

void Engine::SetEntityTransform(u32 id, const Vec3& pos, const Vec3& rotDeg, const Vec3& scale) {
    if (Entity* e = m_scene.FindEntity(id)) {
        e->transform.position = pos;
        e->transform.rotationDeg = rotDeg;
        e->transform.scale = {Clamp(scale.x, 0.05f, 300.0f), Clamp(scale.y, 0.05f, 300.0f), Clamp(scale.z, 0.05f, 300.0f)};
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

void Engine::SetSkyAtmosphereSettings(const SkyAtmosphereSettings& settings) {
    SkyAtmosphereSettings clamped = settings;
    clamped.zenithR = Clamp(clamped.zenithR, 0.0f, 1.0f);
    clamped.zenithG = Clamp(clamped.zenithG, 0.0f, 1.0f);
    clamped.zenithB = Clamp(clamped.zenithB, 0.0f, 1.0f);
    clamped.horizonR = Clamp(clamped.horizonR, 0.0f, 1.0f);
    clamped.horizonG = Clamp(clamped.horizonG, 0.0f, 1.0f);
    clamped.horizonB = Clamp(clamped.horizonB, 0.0f, 1.0f);
    clamped.rayleighScatter = Clamp(clamped.rayleighScatter, 0.0f, 2.5f);
    clamped.mieScatter = Clamp(clamped.mieScatter, 0.0f, 2.5f);
    clamped.sunDiscSize = Clamp(clamped.sunDiscSize, 0.2f, 4.0f);
    clamped.sunGlowIntensity = Clamp(clamped.sunGlowIntensity, 0.0f, 4.0f);
    m_scene.SetSkyAtmosphereSettings(clamped);
}

void Engine::SetVolumetricCloudSettings(const VolumetricCloudSettings& settings) {
    VolumetricCloudSettings clamped = settings;
    clamped.coverage = Clamp(clamped.coverage, 0.0f, 1.0f);
    clamped.density = Clamp(clamped.density, 0.0f, 2.0f);
    clamped.altitude = Clamp(clamped.altitude, 0.4f, 5.0f);
    clamped.cloudScale = Clamp(clamped.cloudScale, 0.25f, 3.0f);
    clamped.windSpeed = Clamp(clamped.windSpeed, 0.0f, 0.25f);
    m_scene.SetVolumetricCloudSettings(clamped);
}

void Engine::SetHeightFogSettings(const HeightFogSettings& settings) {
    HeightFogSettings clamped = settings;
    clamped.colorR = Clamp(clamped.colorR, 0.0f, 1.0f);
    clamped.colorG = Clamp(clamped.colorG, 0.0f, 1.0f);
    clamped.colorB = Clamp(clamped.colorB, 0.0f, 1.0f);
    clamped.density = Clamp(clamped.density, 0.0f, 0.05f);
    clamped.startDistance = Clamp(clamped.startDistance, 0.0f, 120.0f);
    clamped.horizonFalloff = Clamp(clamped.horizonFalloff, 0.02f, 2.0f);
    m_scene.SetHeightFogSettings(clamped);
}

bool Engine::AddComponent(u32 id, ComponentType comp) {
    const bool ok = m_scene.AddComponent(id, comp);
    if (ok && comp == ComponentType::Character) {
        m_animationSystem.Step(m_scene, 0.0f, false, nullptr);
    }
    return ok;
}

bool Engine::RemoveComponent(u32 id, ComponentType comp) {
    return m_scene.RemoveComponent(id, comp);
}

void Engine::SetEntityCameraComponent(u32 id, bool enabled, f32 fovDeg, bool activePreview) {
    if (activePreview) {
        for (Entity& other : m_scene.GetEntitiesMutable()) {
            if (other.id != id) other.camera.activePreview = false;
        }
    }
    if (Entity* e = m_scene.FindEntity(id)) {
        e->camera.enabled = enabled;
        e->camera.fovDeg = Clamp(fovDeg, 20.0f, 110.0f);
        e->camera.activePreview = enabled && activePreview;
    }
}

void Engine::SetEntityAudioComponent(u32 id, bool enabled, const std::string& clipPath, f32 volume, bool loop, bool spatial3D, f32 maxDistance, bool playing) {
    if (Entity* e = m_scene.FindEntity(id)) {
        e->audio.enabled = enabled;
        if (!clipPath.empty()) e->audio.clipPath = clipPath;
        e->audio.volume = Clamp(volume, 0.0f, 1.0f);
        e->audio.loop = loop;
        e->audio.spatial3D = spatial3D;
        e->audio.maxDistance = Clamp(maxDistance, 1.0f, 80.0f);
        e->audio.playing = enabled && playing;
    }
}

void Engine::SetEntityCharacterComponent(u32 id, bool enabled, f32 moveSpeed, f32 runMult, f32 jumpVel, bool followCam) {
    if (Entity* e = m_scene.FindEntity(id)) {
        e->character.enabled = enabled;
        e->character.moveSpeed = Clamp(moveSpeed, 0.5f, 16.0f);
        e->character.runMultiplier = Clamp(runMult, 1.0f, 3.5f);
        e->character.jumpVelocity = Clamp(jumpVel, 1.0f, 18.0f);
        e->character.followCameraEnabled = followCam;
        if (enabled) {
            e->anim.enabled = true;
            e->anim.skeletonId = 1;
            e->anim.useStateMachine = true;
            e->anim.playing = true;
        }
    }
}

void Engine::SetEntityCharacterSettings(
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
) {
    if (Entity* e = m_scene.FindEntity(id)) {
        e->character.enabled = enabled;
        e->character.moveSpeed = Clamp(moveSpeed, 0.5f, 16.0f);
        e->character.runMultiplier = Clamp(runMult, 1.0f, 3.5f);
        e->character.crouchSpeedMultiplier = Clamp(crouchSpeedMult, 0.2f, 0.95f);
        e->character.jumpVelocity = Clamp(jumpVel, 1.0f, 18.0f);
        e->character.capsuleRadius = Clamp(capsuleRadius, 0.15f, 1.2f);
        e->character.capsuleHeight = Clamp(capsuleHeight, 0.9f, 3.0f);
        e->character.crouchHeight = Clamp(crouchHeight, 0.65f, e->character.capsuleHeight);
        if (!e->character.isCrouching) {
            e->character.currentCapsuleHeight = e->character.capsuleHeight;
        }
        e->character.gravityScale = Clamp(gravityScale, 0.2f, 3.5f);
        const i32 clampedMode = std::clamp(cameraMode, 0, 2);
        e->character.cameraMode = static_cast<CharacterCameraMode>(clampedMode);
        e->character.followCameraEnabled = (e->character.cameraMode != CharacterCameraMode::Free);
        e->character.cameraCollisionEnabled = cameraCollision;
        e->character.followDistance = Clamp(followDistance, 1.8f, 12.0f);
        e->character.followHeight = Clamp(followHeight, 0.8f, 3.2f);
        if (enabled) {
            e->anim.enabled = true;
            if (e->anim.skeletonId == 0) e->anim.skeletonId = 1;
            e->anim.useStateMachine = true;
            e->anim.playing = true;
        }
    }
}

void Engine::SetEntityMovementComponent(u32 id, bool enabled, f32 linearSpeed, const Vec3& axis, f32 patrolAmp, const Vec3& rotDegPerSec) {
    if (Entity* e = m_scene.FindEntity(id)) {
        e->movement.enabled = enabled;
        e->movement.linearSpeed = Clamp(linearSpeed, 0.0f, 20.0f);
        e->movement.moveAxis = axis;
        e->movement.patrolAmplitude = Clamp(patrolAmp, 0.0f, 15.0f);
        e->movement.rotateSpeedDegPerSec = rotDegPerSec;
    }
}

u32 Engine::CreatePlayableCharacter(const std::string& name, u32 parentId) {
    const u32 id = m_scene.CreatePlayableCharacterActor(name, parentId);
    m_animationSystem.Step(m_scene, 0.0f, false, nullptr);
    m_scene.SetSelectedEntityId(id, false);
    return id;
}

void Engine::SetCharacterTouchInput(f32 moveX, f32 moveY, bool sprint, bool jump, bool crouch) {
    m_characterController.SetTouchInput(moveX, moveY, sprint, jump, crouch);
}

void Engine::SetCharacterKeyboardInput(bool forward, bool backward, bool left, bool right, bool sprint, bool jump, bool crouch) {
    m_characterController.SetKeyboardInput(forward, backward, left, right, sprint, jump, crouch);
}

std::string Engine::RunCharacterSelfTests() {
    std::string report;
    CharacterController::RunCharacterSelfTests(report);
    return report;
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

void Engine::SetEntitySelectedBone(u32 id, i32 boneIndex) {
    m_animationSystem.SetEntitySelectedBone(m_scene, id, boneIndex);
}

bool Engine::SetEntityBoneOverride(
    u32 id, i32 boneIndex,
    const Vec3& posOffset, const Vec3& rotOffsetDeg, const Vec3& scaleMul
) {
    return m_animationSystem.SetEntityBoneOverride(m_scene, id, boneIndex, posOffset, rotOffsetDeg, scaleMul);
}

void Engine::ResetEntityBoneOverrides(u32 id) {
    m_animationSystem.ResetEntityBoneOverrides(m_scene, id);
}

void Engine::SetEntityAnimStateMachineConfig(
    u32 id, f32 walkThresh, f32 runThresh, f32 transitionDur,
    bool allowJump, bool allowCrouch, i32 defaultState
) {
    m_animationSystem.SetEntityStateMachineConfig(
        m_scene, id, walkThresh, runThresh, transitionDur, allowJump, allowCrouch, defaultState
    );
}

u32 Engine::RegisterSkeletonFromPayload(const std::string& name, const std::string& pipePayload) {
    return m_animationSystem.RegisterSkeletonFromPayload(name, pipePayload, &m_renderer.GetAssetManagerMutable());
}

std::string Engine::RetargetAnimationClip(
    u32 srcSkeletonId, u32 dstSkeletonId, u32 srcClipId,
    const std::string& newClipName, const std::string& boneMapPayload
) {
    u32 outClipId = 0;
    return m_animationSystem.RetargetAnimationClip(
        srcSkeletonId, dstSkeletonId, srcClipId, newClipName, boneMapPayload, outClipId
    );
}

std::string Engine::GetSkeletonsListString() const {
    return m_animationSystem.GetSkeletonsListString();
}

bool Engine::ApplyTerrainBrush(f32 worldX, f32 worldZ, f32 radius, f32 strength, i32 mode, i32 paintLayer, bool pushUndo) {
    if (!m_terrain.IsEnabled()) {
        m_terrain.SetEnabled(true);
    }
    const bool ok = m_terrain.ApplyBrush(worldX, worldZ, radius, strength, static_cast<TerrainBrushMode>(mode), paintLayer, pushUndo);
    if (ok) {
        m_renderer.MarkTerrainMeshDirty();
        m_foliage.ResnapToTerrain(m_terrain);
    }
    return ok;
}

bool Engine::TerrainUndo() {
    const bool ok = m_terrain.Undo();
    if (ok) {
        m_renderer.MarkTerrainMeshDirty();
        m_foliage.ResnapToTerrain(m_terrain);
    }
    return ok;
}

bool Engine::TerrainRedo() {
    const bool ok = m_terrain.Redo();
    if (ok) {
        m_renderer.MarkTerrainMeshDirty();
        m_foliage.ResnapToTerrain(m_terrain);
    }
    return ok;
}

void Engine::FlattenTerrain(f32 heightY) {
    m_terrain.SetEnabled(true);
    m_terrain.FlattenAll(heightY);
    m_renderer.MarkTerrainMeshDirty();
    m_foliage.ResnapToTerrain(m_terrain);
}

void Engine::ResetTerrainProcedural() {
    m_terrain.SetEnabled(true);
    m_terrain.ResetProcedural();
    m_renderer.MarkTerrainMeshDirty();
    m_foliage.ResnapToTerrain(m_terrain);
}

std::string Engine::ExportTerrainCsv() const {
    return m_terrain.ExportHeightmapCsv();
}

bool Engine::ImportTerrainCsv(const std::string& csv) {
    const bool ok = m_terrain.ImportHeightmapCsv(csv);
    if (ok) {
        m_terrain.SetEnabled(true);
        m_renderer.MarkTerrainMeshDirty();
        m_foliage.ResnapToTerrain(m_terrain);
    }
    return ok;
}

u32 Engine::PaintFoliageBrush(f32 cx, f32 cz, f32 radius, i32 count, i32 type, bool randRot, bool randScale, f32 minScale, f32 maxScale) {
    return m_foliage.PaintBrush(cx, cz, radius, count, static_cast<FoliageType>(Clamp(type, 0, 3)), randRot, randScale, minScale, maxScale, m_terrain);
}

u32 Engine::EraseFoliageBrush(f32 cx, f32 cz, f32 radius) {
    return m_foliage.EraseBrush(cx, cz, radius);
}

void Engine::ClearFoliage() {
    m_foliage.ClearAll();
}

std::string Engine::ExportFoliageCsv() const {
    return m_foliage.ExportCsv();
}

bool Engine::ImportFoliageCsv(const std::string& csv) {
    return m_foliage.ImportCsv(csv);
}

u32 Engine::GetFoliageCount() const {
    return m_foliage.GetInstanceCount();
}

void Engine::SetWaterSettings(const WaterSettings& settings) {
    m_waterSettings = settings;
    m_waterSettings.opacity = Clamp(m_waterSettings.opacity, 0.1f, 1.0f);
    m_waterSettings.waveHeight = Clamp(m_waterSettings.waveHeight, 0.0f, 0.8f);
    m_waterSettings.waveSpeed = Clamp(m_waterSettings.waveSpeed, 0.0f, 6.0f);
    m_waterSettings.reflectionStrength = Clamp(m_waterSettings.reflectionStrength, 0.0f, 1.0f);
}

void Engine::SetExposureEV(f32 ev) {
    m_exposureEV = Clamp(ev, -3.0f, 3.0f);
}

void Engine::FrameAllEntities() {
    Vec3 minP{1e9f, 1e9f, 1e9f};
    Vec3 maxP{-1e9f, -1e9f, -1e9f};
    bool any = false;
    for (const Entity& e : m_scene.GetEntities()) {
        if (!m_scene.IsEffectivelyVisible(e.id) || IsEnvironmentEntityType(e.type) || e.type == EntityType::Group) continue;
        const Vec3 p = m_scene.GetWorldMatrix(e.id).GetTranslation();
        minP.x = std::min(minP.x, p.x); minP.y = std::min(minP.y, p.y); minP.z = std::min(minP.z, p.z);
        maxP.x = std::max(maxP.x, p.x); maxP.y = std::max(maxP.y, p.y); maxP.z = std::max(maxP.z, p.z);
        any = true;
    }
    if (!any) {
        ResetCamera();
        return;
    }
    const Vec3 center{(minP.x + maxP.x) * 0.5f, (minP.y + maxP.y) * 0.5f, (minP.z + maxP.z) * 0.5f};
    const f32 span = std::max({maxP.x - minP.x, maxP.y - minP.y, maxP.z - minP.z, 2.0f});
    m_camera.FocusOn(center, span * 1.45f + 2.5f);
}

u32 Engine::CreateMaterial(const std::string& name, const Vec3& baseColor, f32 metallic, f32 roughness) {
    return m_materials.CreateMaterial(name, baseColor, metallic, roughness);
}

bool Engine::UpdateMaterial(
    u32 id, const Vec3& baseColor, f32 metallic, f32 roughness, f32 normalStrength,
    const Vec3& emissive, f32 uvTiling, bool useChecker, f32 alpha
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
    m->alpha = Clamp(alpha, 0.05f, 1.0f);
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

bool Engine::AssignMaterialTextureSlot(u32 materialId, u32 textureId, i32 slot) {
    MaterialAsset* m = m_materials.Find(materialId);
    if (!m) return false;
    switch (slot) {
        case 0: m->albedoTextureId = textureId; return true;
        case 1: m->normalTextureId = textureId; return true;
        case 2: m->metallicRoughnessTextureId = textureId; return true;
        case 3: m->occlusionTextureId = textureId; return true;
        case 4: m->emissiveTextureId = textureId; return true;
        default: return false;
    }
}

bool Engine::SetMaterialPbrExtras(u32 materialId, f32 alphaCutoff, bool doubleSided) {
    MaterialAsset* m = m_materials.Find(materialId);
    if (!m) return false;
    m->alphaCutoff = Clamp(alphaCutoff, 0.0f, 0.99f);
    m->doubleSided = doubleSided;
    return true;
}

u32 Engine::RegisterBoneAnimationClip(const std::string& name, f32 durationSec, bool loop, const std::string& boneTracksPayload) {
    u32 clipId = 0;
    if (m_animationSystem.RegisterBoneAnimationClipFromPayload(name, durationSec, loop, boneTracksPayload, clipId)) {
        return clipId;
    }
    return 0;
}

u32 Engine::ImportGltfPartEntity(
    const std::string& name,
    u32 parentId,
    const std::string& objSource,
    bool isSkinned,
    u32 materialId,
    const Vec3& pos,
    const Vec3& rotDeg,
    const Vec3& scale,
    u32 skeletonId
) {
    const u32 meshId = isSkinned
        ? m_renderer.RegisterCustomSkeletalMesh(objSource)
        : m_renderer.RegisterCustomObjMesh(objSource);
    if (meshId == 0) return 0;

    const u32 entityId = isSkinned
        ? m_scene.CreateSkinnedCharacterActor(name, parentId)
        : m_scene.CreateEntity(name, EntityType::CustomMesh, parentId);
    if (Entity* e = m_scene.FindEntity(entityId)) {
        e->customMeshId = meshId;
        e->transform.position = pos;
        e->transform.rotationDeg = rotDeg;
        e->transform.scale = {
            std::fabs(scale.x) < 1e-4f ? 1.0f : scale.x,
            std::fabs(scale.y) < 1e-4f ? 1.0f : scale.y,
            std::fabs(scale.z) < 1e-4f ? 1.0f : scale.z
        };
        if (materialId > 0 && m_materials.Find(materialId) != nullptr) {
            e->materialId = materialId;
        }
        e->castShadows = true;
        e->receiveShadows = true;
        if (isSkinned) {
            e->anim.enabled = true;
            e->anim.skeletonId = (skeletonId > 0) ? skeletonId : 1u;
            e->anim.playing = true;
            e->anim.loop = true;
        }
        m_scene.MarkTransformDirty(entityId);
    }
    m_scene.UpdateWorldTransforms();
    if (isSkinned) {
        m_animationSystem.Step(m_scene, 0.0f, false, nullptr);
    }
    m_scene.SetSelectedEntityId(entityId);
    return entityId;
}

bool Engine::BindVehicleWheelEntity(u32 vehicleId, i32 wheelIndex, u32 wheelEntityId) {
    if (wheelIndex < 0 || wheelIndex >= 4) return false;
    Entity* veh = m_scene.FindEntity(vehicleId);
    if (!veh || !veh->vehicle.enabled) return false;
    Entity* wEnt = m_scene.FindEntity(wheelEntityId);
    if (!wEnt) return false;
    veh->vehicle.wheels[static_cast<size_t>(wheelIndex)].visualEntityId = wheelEntityId;
    veh->vehicle.wheels[static_cast<size_t>(wheelIndex)].localPosition = wEnt->transform.position;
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
    // Compact newline-separated pipe-delimited records (78 fields).
    // [0..25]: id|parentId|name|type|visible|castShadow|recvShadow|matId|autoRot|px|py|pz|rx|ry|rz|sx|sy|sz|lr|lg|lb|lint|lrange|linner|louter|lshadow
    // [26..34]: physEnabled|mass|density|gravityEnabled|isStatic|isKinematic|collisionEnabled|collisionShape|isGrounded
    // [35..45]: vehEnabled|vehMass|engineForce|brakeForce|maxSteerDeg|maxSpeedKmh|gearCount|wheelRadius|suspStrength|suspDamping|vehGear
    // [46..57]: animEnabled|skeletonId|clipId|secondaryClipId|blendWeight|playbackSpeed|animTimeSec|animPlaying|animLoop|useStateMachine|smSpeedParam|bindToVehicle
    // [58..77]: hasMesh|hasLight|lightKind|camEnabled|camFov|camPreview|audioEnabled|audioVol|audioLoop|audioSpatial|audioMaxDist|audioPlaying|charEnabled|charSpeed|charRunMult|charJump|charFollowCam|moveEnabled|moveSpeed|moveRotY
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
           << (e.anim.bindToVehicle ? 1 : 0) << '|'
           << (e.hasStaticMeshComponent ? 1 : 0) << '|'
           << (e.hasLightComponent ? 1 : 0) << '|'
           << static_cast<i32>(e.lightKind) << '|'
           << (e.camera.enabled ? 1 : 0) << '|'
           << e.camera.fovDeg << '|'
           << (e.camera.activePreview ? 1 : 0) << '|'
           << (e.audio.enabled ? 1 : 0) << '|'
           << e.audio.volume << '|'
           << (e.audio.loop ? 1 : 0) << '|'
           << (e.audio.spatial3D ? 1 : 0) << '|'
           << e.audio.maxDistance << '|'
           << (e.audio.playing ? 1 : 0) << '|'
           << (e.character.enabled ? 1 : 0) << '|'
           << e.character.moveSpeed << '|'
           << e.character.runMultiplier << '|'
           << e.character.jumpVelocity << '|'
           << (e.character.followCameraEnabled ? 1 : 0) << '|'
           << (e.movement.enabled ? 1 : 0) << '|'
           << e.movement.linearSpeed << '|'
           << e.movement.rotateSpeedDegPerSec.y << '|'
           << (e.locked ? 1 : 0) << '|'
           << e.character.crouchSpeedMultiplier << '|'
           << e.character.crouchHeight << '|'
           << static_cast<i32>(e.character.cameraMode) << '|'
           << (e.character.cameraCollisionEnabled ? 1 : 0) << '|'
           << e.character.capsuleRadius << '|'
           << e.character.capsuleHeight << '|'
           << e.character.gravityScale << '|'
           << e.character.followDistance << '|'
           << e.character.followHeight << '|'
           << (e.character.isCrouching ? 1 : 0) << '\n';
    }
    return ss.str();
}

std::string Engine::GetMaterialsStateString() const {
    // id|name|r|g|b|metallic|roughness|normalStr|er|eg|eb|albedoTexId|normalTexId|checker|uvTiling|alpha
    std::ostringstream ss;
    ss << std::fixed << std::setprecision(3);
    for (const MaterialAsset& m : m_materials.GetAll()) {
        ss << m.id << '|' << SanitizePipe(m.name) << '|'
           << m.baseColor.x << '|' << m.baseColor.y << '|' << m.baseColor.z << '|'
           << m.metallic << '|' << m.roughness << '|' << m.normalStrength << '|'
           << m.emissive.x << '|' << m.emissive.y << '|' << m.emissive.z << '|'
           << m.albedoTextureId << '|' << m.normalTextureId << '|'
           << (m.useCheckerPattern ? 1 : 0) << '|' << m.uvTiling << '|' << m.alpha << '\n';
    }
    return ss.str();
}

std::string Engine::GetEnvironmentStateString() const {
    const SkyAtmosphereSettings& sky = m_scene.GetSkyAtmosphereSettings();
    const VolumetricCloudSettings& cloud = m_scene.GetVolumetricCloudSettings();
    const HeightFogSettings& fog = m_scene.GetHeightFogSettings();
    std::ostringstream ss;
    ss << std::fixed << std::setprecision(4);
    ss << sky.zenithR << '|' << sky.zenithG << '|' << sky.zenithB << '|'
       << sky.horizonR << '|' << sky.horizonG << '|' << sky.horizonB << '|'
       << sky.rayleighScatter << '|' << sky.mieScatter << '|'
       << sky.sunDiscSize << '|' << sky.sunGlowIntensity << '|'
       << cloud.coverage << '|' << cloud.density << '|' << cloud.altitude << '|'
       << cloud.cloudScale << '|' << cloud.windSpeed << '|'
       << fog.colorR << '|' << fog.colorG << '|' << fog.colorB << '|'
       << fog.density << '|' << fog.startDistance << '|' << fog.horizonFalloff;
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
