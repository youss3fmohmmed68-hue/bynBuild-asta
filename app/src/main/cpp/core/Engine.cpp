#include "core/Engine.h"
#include "core/Log.h"
#include <cmath>
#include <iomanip>
#include <sstream>

namespace asta {

Engine::Engine() = default;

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
    m_scene.BuildDefaultEditorScene();
    m_state.store(EngineState::Initialized, std::memory_order_release);

    ASTA_LOGI("ASTA ENGINE Core initialized (Phase 2 Desktop Editor).");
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
    m_scene.Update(m_timer.GetDeltaTime(), m_isPlaying);

    RenderStats stats{};
    m_renderer.RenderFrame(m_scene, m_camera, m_materials, m_transformTool, m_showGizmos, m_isPlaying, stats);
    stats.fps = m_timer.GetSmoothedFps();
    stats.frameTimeMs = m_timer.GetRawFrameTimeMs();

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
    if (m_isPlaying || m_transformTool == TransformTool::Select) {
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
    } else if (m_transformTool == TransformTool::Rotate) {
        selected->transform.rotationDeg.y += deltaX * 0.35f;
        selected->transform.rotationDeg.x += deltaY * 0.35f;
    } else if (m_transformTool == TransformTool::Scale) {
        const f32 delta = (deltaX - deltaY) * 0.004f;
        selected->transform.scale.x = Clamp(selected->transform.scale.x + delta, 0.1f, 8.0f);
        selected->transform.scale.y = Clamp(selected->transform.scale.y + delta, 0.1f, 8.0f);
        selected->transform.scale.z = Clamp(selected->transform.scale.z + delta, 0.1f, 8.0f);
    }
}

void Engine::OnTwoFingerPan(f32 deltaX, f32 deltaY) {
    m_camera.Pan(deltaX, deltaY);
}

void Engine::OnPinchZoom(f32 scaleFactor) {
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
        m_isPlaying = true;
    } else {
        m_isPlaying = false;
        m_scene.RestorePlaySnapshot();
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
    if (Entity* e = m_scene.FindEntity(id)) e->visible = visible;
}

void Engine::SetEntityTransform(u32 id, const Vec3& pos, const Vec3& rotDeg, const Vec3& scale) {
    if (Entity* e = m_scene.FindEntity(id)) {
        e->transform.position = pos;
        e->transform.rotationDeg = rotDeg;
        e->transform.scale = {Clamp(scale.x, 0.05f, 20.0f), Clamp(scale.y, 0.05f, 20.0f), Clamp(scale.z, 0.05f, 20.0f)};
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
    m_materials.BuildDefaults();
    m_scene.BuildDefaultEditorScene();
    m_camera.Reset();
}

void Engine::LoadValidationScene() {
    m_isPlaying = false;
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

void Engine::LoadStressTestScene(i32 meshCount) {
    m_isPlaying = false;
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
    // Compact newline-separated pipe-delimited records for zero-overhead Kotlin sync.
    // id|parentId|name|type|visible|castShadow|recvShadow|matId|autoRot|px|py|pz|rx|ry|rz|sx|sy|sz|lr|lg|lb|lint|lrange|linner|louter|lshadow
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
           << (e.light.castShadows ? 1 : 0) << '\n';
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

    std::ostringstream ss;
    ss << std::fixed << std::setprecision(2);
    ss << "ASTA ENGINE 0.2 Native Graphics Diagnostics\n";
    ss << "-------------------------------------------\n";
    ss << "Engine State: " << stateLabel << "\n";
    ss << "Renderer Ready: " << (m_renderer.IsReady() ? "YES" : "NO") << "\n";
    ss << "Viewport: " << m_viewportWidth << " x " << m_viewportHeight << "\n";
    ss << "GPU Vendor: " << m_renderer.GetGpuVendor() << "\n";
    ss << "GPU Renderer: " << m_renderer.GetGpuRenderer() << "\n";
    ss << "OpenGL ES Version: " << m_renderer.GetGlVersion() << "\n";
    ss << "GLSL ES Version: " << m_renderer.GetGlslVersion() << "\n";
    ss << "Shadow Map Resolution: " << shadowRes << " x " << shadowRes << "\n";
    ss << "Active Textures (GPU): " << texCount << "\n";
    ss << "Validation Normal Map ID: " << m_renderer.GetValidationNormalTextureId() << "\n";
    ss << "GL Error Count (sampled / 60 frames): " << glErrCount << "\n";
    ss << "Last GL Error: 0x" << std::hex << lastGlErr << std::dec
       << (lastGlErr == 0 ? " (GL_NO_ERROR)" : "") << "\n";
    ss << "Scene Actors: " << entityCount << " (Meshes: " << meshActors
       << ", Dir: " << dirLights << ", Point: " << pointLights
       << ", Spot: " << spotLights << ")\n";
    ss << "PBR Materials: " << materialCount << "\n";
    ss << "Camera: " << projLabel << " | Distance: " << m_camera.GetDistance()
       << " | Yaw: " << m_camera.GetYawDegrees() << " | Pitch: " << m_camera.GetPitchDegrees() << "\n";
    ss << "Note: Verify driver/EGL warnings on target hardware via:\n";
    ss << "  adb logcat -s ASTA_ENGINE ASTA_EGL\n";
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
