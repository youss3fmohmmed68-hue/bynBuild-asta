#pragma once

#include "core/Timer.h"
#include "core/Types.h"
#include "renderer/Camera.h"
#include "renderer/Material.h"
#include "renderer/Renderer.h"
#include "scene/Scene.h"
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
    void OnDrawFrame();
    void OnPause();
    void OnResume();
    void OnDestroy();

    // Viewport input
    void OnTouchDrag(f32 deltaX, f32 deltaY);
    void OnTwoFingerPan(f32 deltaX, f32 deltaY);
    void OnPinchZoom(f32 scaleFactor);
    u32 OnTapSelect(f32 screenX, f32 screenY);

    // Editor tools & viewport settings
    void SetProjectionMode(ProjectionMode mode);
    void SetTransformTool(TransformTool tool);
    void SetRenderMode(RenderMode mode);
    void SetShadowQuality(ShadowQuality quality);
    void SetGridVisible(bool visible);
    void SetAxesVisible(bool visible);
    void SetGizmosVisible(bool visible);
    void FocusSelectedEntity();
    void ResetCamera();
    bool RecompileShaders();

    // Play / Stop preview mode
    void SetPlaying(bool playing);
    bool IsPlaying() const { return m_isPlaying; }

    // Scene Entity CRUD
    u32 CreateEntity(const std::string& name, EntityType type, u32 parentId);
    bool DeleteEntity(u32 id);
    u32 DuplicateEntity(u32 id);
    bool RenameEntity(u32 id, const std::string& name);
    bool ReparentEntity(u32 id, u32 newParentId);
    void SelectEntity(u32 id);
    void SetEntityVisible(u32 id, bool visible);
    void SetEntityTransform(u32 id, const Vec3& pos, const Vec3& rotDeg, const Vec3& scale);
    void SetEntityMaterial(u32 id, u32 materialId);
    void SetEntityShadows(u32 id, bool castShadows, bool receiveShadows);
    void SetEntityLight(u32 id, const Vec3& color, f32 intensity, f32 range, f32 innerCone, f32 outerCone, bool castShadows);
    void SetEntityAutoRotate(u32 id, bool autoRotate);
    void SetAmbientLighting(const Vec3& color, f32 intensity);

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
        bool useChecker
    );
    bool AssignMaterialTexture(u32 materialId, u32 textureId, bool isNormalMap);
    bool DeleteMaterial(u32 id);
    u32 UploadTextureRGBA(const std::string& name, const u8* rgba, i32 width, i32 height, bool isNormalMap);
    u32 ImportObjEntity(const std::string& name, const std::string& objSource);

    // Scene Reset / Snapshot replacement
    void ResetDefaultScene();
    void LoadValidationScene();
    void LoadStressTestScene(i32 meshCount);
    void ClearScene();

    // Thread-safe snapshots for Kotlin UI
    EngineTelemetry GetTelemetry() const;
    std::string GetSceneStateString() const;
    std::string GetMaterialsStateString() const;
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
    bool m_showGizmos = true;
    bool m_isPlaying = false;
    i32 m_viewportWidth = 1;
    i32 m_viewportHeight = 1;

    Timer m_timer;
    Camera m_camera;
    MaterialLibrary m_materials;
    Renderer m_renderer;
    Scene m_scene;

    mutable std::mutex m_telemetryMutex;
    EngineTelemetry m_latestTelemetry{};
    std::string m_gpuRenderer = "OpenGL ES 3.0";
    std::string m_glVersion = "OpenGL ES 3.0";
};

} // namespace asta
