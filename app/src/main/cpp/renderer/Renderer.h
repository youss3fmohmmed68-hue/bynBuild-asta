#pragma once

#include "core/Types.h"
#include "renderer/Camera.h"
#include "renderer/Material.h"
#include "renderer/Mesh.h"
#include "renderer/Shader.h"
#include "renderer/ShadowMap.h"
#include "renderer/Texture.h"
#include "scene/Scene.h"
#include <string>
#include <unordered_map>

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
        RenderStats& outStats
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

    u32 RegisterCustomObjMesh(const std::string& objSource);
    u32 RegisterTextureRGBA(const std::string& name, const u8* rgba, i32 w, i32 h, bool isNormal);
    bool HasTexture(u32 id) const { return m_textures.GetTexture(id) != nullptr; }
    u32 GetValidationNormalTextureId() const { return m_textures.GetValidationNormalId(); }
    u32 GetActiveTextureCount() const { return m_textures.GetActiveCount(); }
    u32 GetGlErrorCount() const { return m_glErrorCount; }
    u32 GetLastGlError() const { return m_lastGlError; }

    bool IsReady() const { return m_initialized; }
    const std::string& GetGpuVendor() const { return m_gpuVendor; }
    const std::string& GetGpuRenderer() const { return m_gpuRenderer; }
    const std::string& GetGlVersion() const { return m_glVersion; }
    const std::string& GetGlslVersion() const { return m_glslVersion; }
    u32 GetShadowMapResolution() const { return static_cast<u32>(m_shadowMap.GetResolution()); }

private:
    bool BuildShaders();
    bool BuildBuiltinMeshes();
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

    Shader m_pbrShader;
    Shader m_shadowShader;
    Shader m_lineShader;

    ShadowMap m_shadowMap;
    TextureManager m_textures;

    Mesh m_cubeMesh;
    Mesh m_sphereMesh;
    Mesh m_planeMesh;
    Mesh m_cylinderMesh;
    Mesh m_coneMesh;

    LineMesh m_gridMesh;
    LineMesh m_axesMesh;
    LineMesh m_gizmoTranslate;
    LineMesh m_gizmoRotate;
    LineMesh m_gizmoScale;
    LineMesh m_lightDiamond;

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
