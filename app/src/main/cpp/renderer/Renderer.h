#pragma once

#include "animation/AnimationSystem.h"
#include "core/AssetManager.h"
#include "core/GpuMemoryTracker.h"
#include "core/Types.h"
#include "physics/PhysicsWorld.h"
#include "renderer/Camera.h"
#include "renderer/GpuProfiler.h"
#include "renderer/Material.h"
#include "renderer/Mesh.h"
#include "renderer/RenderBatcher.h"
#include "renderer/Shader.h"
#include "renderer/ShadowMap.h"
#include "renderer/Texture.h"
#include "scene/Scene.h"
#include "vehicle/VehiclePhysics.h"
#include "world/FoliageSystem.h"
#include "world/TerrainSystem.h"
#include <string>
#include <unordered_map>
#include <vector>

namespace asta {

// OpenGL ES 3.0 Forward PBR + Real-Time Shadow Mapping Renderer.
class Renderer {
public:
    Renderer() = default;
    ~Renderer();

    Renderer(const Renderer&) = delete;
    Renderer& operator=(const Renderer&) = delete;

    bool Initialize();
    void Shutdown();
    void OnResize(i32 width, i32 height);

    void RenderFrame(
        const Scene& scene,
        const Camera& camera,
        const MaterialLibrary& materials,
        TransformTool activeTool,
        bool showGizmos,
        bool isPlaying,
        RenderStats& outStats,
        const PhysicsWorld* physicsWorld = nullptr,
        const TerrainSystem* terrain = nullptr,
        const VehiclePhysicsSystem* vehicleSystem = nullptr,
        const AnimationSystem* animationSystem = nullptr,
        f32 deltaTimeSec = 0.016f,
        GizmoAxisLock axisLock = GizmoAxisLock::Free,
        const FoliageSystem* foliage = nullptr,
        const WaterSettings* water = nullptr,
        f32 exposureEV = 0.0f
    );

    bool RecompileShaders();

    void SetRenderMode(RenderMode mode) { m_renderMode = mode; }
    RenderMode GetRenderMode() const { return m_renderMode; }

    void SetShadowQuality(ShadowQuality quality);
    ShadowQuality GetShadowQuality() const { return m_shadowQuality; }

    void SetGridVisible(bool visible) { m_showGrid = visible; }
    bool IsGridVisible() const { return m_showGrid; }

    void SetAxesVisible(bool visible) { m_showAxes = visible; }
    bool IsAxesVisible() const { return m_showAxes; }

    void SetFrustumCullingEnabled(bool enabled) { m_frustumCullingEnabled = enabled; }
    bool IsFrustumCullingEnabled() const { return m_frustumCullingEnabled; }

    void SetBatchingEnabled(bool enabled) { m_batchingEnabled = enabled; }
    bool IsBatchingEnabled() const { return m_batchingEnabled; }

    void SetPhysicsDebugVisible(bool visible) { m_showPhysicsDebug = visible; }
    bool IsPhysicsDebugVisible() const { return m_showPhysicsDebug; }
    void SetVehicleDebugVisible(bool visible) { m_showVehicleDebug = visible; }
    bool IsVehicleDebugVisible() const { return m_showVehicleDebug; }
    void SetSkeletonDebugVisible(bool visible) { m_showSkeletonDebug = visible; }
    bool IsSkeletonDebugVisible() const { return m_showSkeletonDebug; }
    void MarkTerrainMeshDirty() { m_terrainMeshBuilt = false; }
    AssetManager& GetAssetManagerMutable() { return m_assetManager; }

    u32 RegisterCustomObjMesh(const std::string& objSource);
    u32 RegisterCustomSkeletalMesh(const std::string& objSource);
    u32 RegisterTextureRGBA(const std::string& name, const u8* rgba, i32 w, i32 h, bool isNormal);
    u32 ReleaseUnusedAssets(const Scene& scene, const MaterialLibrary& materials);
    bool HasTexture(u32 id) const { return m_textures.GetTexture(id) != nullptr; }
    u32 GetValidationNormalTextureId() const { return m_textures.GetValidationNormalId(); }
    u32 GetActiveTextureCount() const { return m_textures.GetActiveCount(); }
    u32 GetGlErrorCount() const { return m_glErrorCount; }
    u32 GetLastGlError() const { return m_lastGlError; }
    u64 GetTotalGpuMemoryBytes() const;
    GpuMemorySnapshot GetGpuMemorySnapshot() const;
    u32 GetAssetCacheHits() const { return m_assetManager.GetCacheHits() + m_textures.GetCacheHits(); }
    bool IsGpuTimingSupported() const { return m_profiler.IsGpuTimingSupported(); }
    u32 GetCustomMeshCount() const { return static_cast<u32>(m_customMeshes.size()); }

    bool IsReady() const { return m_initialized; }
    const std::string& GetGpuVendor() const { return m_gpuVendor; }
    const std::string& GetGpuRenderer() const { return m_gpuRenderer; }
    const std::string& GetGlVersion() const { return m_glVersion; }
    const std::string& GetGlslVersion() const { return m_glslVersion; }
    u32 GetShadowMapResolution() const { return static_cast<u32>(m_shadowMap.GetResolution()); }

private:
    bool BuildShaders();
    bool BuildBuiltinMeshes();
    bool BuildSkyQuad();
    void DestroySkyQuad();
    void QueryGlCapabilities();
    const Mesh* ResolveMesh(const Entity& entity) const;
    Vec3 ComputeLightDirection(const Entity& lightEntity) const;

    bool m_initialized = false;
    i32 m_viewportWidth = 1;
    i32 m_viewportHeight = 1;

    RenderMode m_renderMode = RenderMode::Lit;
    ShadowQuality m_shadowQuality = ShadowQuality::Medium;
    bool m_showGrid = true;
    bool m_showAxes = true;
    bool m_frustumCullingEnabled = true;
    bool m_batchingEnabled = true;
    bool m_showPhysicsDebug = false;
    bool m_showVehicleDebug = false;
    bool m_showSkeletonDebug = true;
    bool m_terrainMeshBuilt = false;

    Shader m_pbrShader;
    Shader m_skyShader;
    Shader m_shadowShader;
    Shader m_lineShader;
    Shader m_waterShader;

    GLuint m_skyQuadVao = 0;
    GLuint m_skyQuadVbo = 0;
    f32 m_skyTimeSec = 0.0f;

    ShadowMap m_shadowMap;
    TextureManager m_textures;
    AssetManager m_assetManager;
    GpuMemoryTracker m_gpuMemTracker;
    GpuProfiler m_profiler;
    RenderBatcher m_shadowBatcher;
    RenderBatcher m_pbrBatcher;
    std::vector<Mat4> m_instanceModelsScratch;
    std::vector<f32> m_instanceSelectedScratch;

    Mesh m_cubeMesh;
    Mesh m_sphereMesh;
    Mesh m_planeMesh;
    Mesh m_waterMesh;
    Mesh m_cylinderMesh;
    Mesh m_coneMesh;
    Mesh m_capsuleMesh;
    Mesh m_terrainMesh;
    Mesh m_skinnedHumanoidMesh;

    LineMesh m_gridMesh;
    LineMesh m_axesMesh;
    LineMesh m_gizmoTranslate;
    LineMesh m_gizmoRotate;
    LineMesh m_gizmoScale;
    LineMesh m_lightDiamond;
    LineMesh m_envMarkersMesh;
    std::vector<LineVertex> m_envMarkerVertsScratch;
    LineMesh m_physicsDebugMesh;
    std::vector<PhysicsDebugLine> m_physicsDebugLinesScratch;
    std::vector<LineVertex> m_physicsDebugVertsScratch;

    u32 m_nextCustomMeshId = 1;
    std::unordered_map<u32, Mesh> m_customMeshes;

    std::string m_gpuVendor = "Unknown";
    std::string m_gpuRenderer = "Unknown";
    std::string m_glVersion = "OpenGL ES 3.0";
    std::string m_glslVersion = "GLSL ES 3.00";
    u64 m_frameCounter = 0;
    u32 m_glErrorCount = 0;
    u32 m_lastGlError = 0;
};

} // namespace asta
