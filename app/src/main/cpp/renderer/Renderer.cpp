#include "renderer/Renderer.h"
#include "character/CharacterController.h"
#include "core/Log.h"
#include "math/Frustum.h"
#include <GLES3/gl3.h>
#include <array>
#include <cmath>
#include <unordered_set>
#include <vector>

namespace asta {

namespace {

// Pass 1: Shadow depth vertex/fragment shader (supports single, instanced, and GPU-skinned draws)
const char* kShadowVertexShaderSrc = R"(#version 300 es
precision highp float;

layout(location = 0) in vec3 aPosition;
layout(location = 4) in vec4 aInstCol0;
layout(location = 5) in vec4 aInstCol1;
layout(location = 6) in vec4 aInstCol2;
layout(location = 7) in vec4 aInstCol3;
layout(location = 9) in vec4 aBoneIndices;
layout(location = 10) in vec4 aBoneWeights;

uniform mat4 uLightSpaceMatrix;
uniform mat4 uModel;
uniform int uUseInstancing;
uniform int uUseSkinning;
uniform mat4 uBoneMatrices[32];

void main() {
    mat4 modelMat = (uUseInstancing != 0)
        ? mat4(aInstCol0, aInstCol1, aInstCol2, aInstCol3)
        : uModel;
    vec4 localPos = vec4(aPosition, 1.0);
    if (uUseSkinning != 0) {
        int b0 = clamp(int(aBoneIndices.x + 0.5), 0, 31);
        int b1 = clamp(int(aBoneIndices.y + 0.5), 0, 31);
        int b2 = clamp(int(aBoneIndices.z + 0.5), 0, 31);
        int b3 = clamp(int(aBoneIndices.w + 0.5), 0, 31);
        mat4 skinMat = uBoneMatrices[b0] * aBoneWeights.x +
                       uBoneMatrices[b1] * aBoneWeights.y +
                       uBoneMatrices[b2] * aBoneWeights.z +
                       uBoneMatrices[b3] * aBoneWeights.w;
        localPos = skinMat * localPos;
    }
    gl_Position = uLightSpaceMatrix * modelMat * localPos;
}
)";

const char* kShadowFragmentShaderSrc = R"(#version 300 es
precision mediump float;
void main() {
    // Depth written automatically to shadow framebuffer.
}
)";

// Pass 2: Cook-Torrance PBR Forward Shader (Directional + 4 Point + 2 Spot + 3x3 PCF Shadows + Normal Map + Instancing + GPU Skinning)
const char* kPbrVertexShaderSrc = R"(#version 300 es
precision highp float;

layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec3 aColor;
layout(location = 3) in vec2 aUv;
layout(location = 4) in vec4 aInstCol0;
layout(location = 5) in vec4 aInstCol1;
layout(location = 6) in vec4 aInstCol2;
layout(location = 7) in vec4 aInstCol3;
layout(location = 8) in float aInstSelected;
layout(location = 9) in vec4 aBoneIndices;
layout(location = 10) in vec4 aBoneWeights;

uniform mat4 uModel;
uniform mat4 uViewProj;
uniform mat4 uLightSpaceMatrix;
uniform int uUseInstancing;
uniform int uIsSelected;
uniform int uUseSkinning;
uniform mat4 uBoneMatrices[32];

out vec3 vWorldPos;
out vec3 vWorldNormal;
out vec3 vColor;
out vec2 vUv;
out vec4 vLightSpacePos;
flat out int vIsSelected;

void main() {
    mat4 modelMat = (uUseInstancing != 0)
        ? mat4(aInstCol0, aInstCol1, aInstCol2, aInstCol3)
        : uModel;
    vec4 localPos = vec4(aPosition, 1.0);
    vec3 localNormal = aNormal;
    if (uUseSkinning != 0) {
        int b0 = clamp(int(aBoneIndices.x + 0.5), 0, 31);
        int b1 = clamp(int(aBoneIndices.y + 0.5), 0, 31);
        int b2 = clamp(int(aBoneIndices.z + 0.5), 0, 31);
        int b3 = clamp(int(aBoneIndices.w + 0.5), 0, 31);
        mat4 skinMat = uBoneMatrices[b0] * aBoneWeights.x +
                       uBoneMatrices[b1] * aBoneWeights.y +
                       uBoneMatrices[b2] * aBoneWeights.z +
                       uBoneMatrices[b3] * aBoneWeights.w;
        localPos = skinMat * localPos;
        localNormal = normalize(mat3(skinMat) * localNormal);
    }
    vec4 worldPos = modelMat * localPos;
    vWorldPos = worldPos.xyz;
    // Safe non-uniform scale normal transform from column basis
    mat3 normalMat = mat3(
        normalize(vec3(modelMat[0].xyz)),
        normalize(vec3(modelMat[1].xyz)),
        normalize(vec3(modelMat[2].xyz))
    );
    vWorldNormal = normalize(normalMat * localNormal);
    vColor = aColor;
    vUv = aUv;
    vLightSpacePos = uLightSpaceMatrix * worldPos;
    vIsSelected = (uUseInstancing != 0) ? int(aInstSelected + 0.5) : uIsSelected;
    gl_Position = uViewProj * worldPos;
}
)";

const char* kPbrFragmentShaderSrc = R"(#version 300 es
precision highp float;

const float PI = 3.14159265359;
const int MAX_POINT_LIGHTS = 4;
const int MAX_SPOT_LIGHTS = 2;

in vec3 vWorldPos;
in vec3 vWorldNormal;
in vec3 vColor;
in vec2 vUv;
in vec4 vLightSpacePos;
flat in int vIsSelected;

uniform vec3 uCameraPos;
uniform int uShadingMode; // 0 = Lit PBR, 1 = Unlit

// Material uniforms
uniform vec3 uBaseColor;
uniform float uMetallic;
uniform float uRoughness;
uniform float uNormalStrength;
uniform vec3 uEmissive;
uniform float uUvTiling;
uniform float uAlpha;
uniform int uUseAlbedoMap;
uniform int uUseNormalMap;
uniform sampler2D uAlbedoMap;
uniform sampler2D uNormalMap;

// Shadow uniforms
uniform int uShadowsEnabled;
uniform int uReceiveShadows;
uniform sampler2D uShadowMap;
uniform float uShadowTexelSize;

// Ambient
uniform vec3 uAmbientColor;
uniform float uAmbientIntensity;

// Directional Light
uniform int uHasDirLight;
uniform vec3 uDirLightDir;
uniform vec3 uDirLightColor;
uniform float uDirLightIntensity;

// Point Lights
uniform int uPointLightCount;
uniform vec3 uPointPos[MAX_POINT_LIGHTS];
uniform vec3 uPointColor[MAX_POINT_LIGHTS];
uniform float uPointIntensity[MAX_POINT_LIGHTS];
uniform float uPointRange[MAX_POINT_LIGHTS];

// Spot Lights
uniform int uSpotLightCount;
uniform vec3 uSpotPos[MAX_SPOT_LIGHTS];
uniform vec3 uSpotDir[MAX_SPOT_LIGHTS];
uniform vec3 uSpotColor[MAX_SPOT_LIGHTS];
uniform float uSpotIntensity[MAX_SPOT_LIGHTS];
uniform float uSpotRange[MAX_SPOT_LIGHTS];
uniform float uSpotInnerCos[MAX_SPOT_LIGHTS];
uniform float uSpotOuterCos[MAX_SPOT_LIGHTS];

out vec4 fragColor;

float DistributionGGX(vec3 N, vec3 H, float roughness) {
    float a = roughness * roughness;
    float a2 = a * a;
    float NdotH = max(dot(N, H), 0.0);
    float NdotH2 = NdotH * NdotH;
    float denom = (NdotH2 * (a2 - 1.0) + 1.0);
    denom = PI * denom * denom + 0.0001;
    return a2 / denom;
}

float GeometrySchlickGGX(float NdotV, float roughness) {
    float r = roughness + 1.0;
    float k = (r * r) / 8.0;
    return NdotV / (NdotV * (1.0 - k) + k + 0.0001);
}

float GeometrySmith(vec3 N, vec3 V, vec3 L, float roughness) {
    float NdotV = max(dot(N, V), 0.0);
    float NdotL = max(dot(N, L), 0.0);
    return GeometrySchlickGGX(NdotV, roughness) * GeometrySchlickGGX(NdotL, roughness);
}

vec3 FresnelSchlick(float cosTheta, vec3 F0) {
    return F0 + (1.0 - F0) * pow(clamp(1.0 - cosTheta, 0.0001, 1.0), 5.0);
}

vec3 EvaluateBRDF(vec3 N, vec3 V, vec3 L, vec3 radiance, vec3 albedo, float metallic, float roughness, vec3 F0) {
    float NdotL = max(dot(N, L), 0.0);
    if (NdotL <= 0.0) return vec3(0.0);

    vec3 H = normalize(V + L);
    float D = DistributionGGX(N, H, roughness);
    float G = GeometrySmith(N, V, L, roughness);
    vec3 F = FresnelSchlick(max(dot(H, V), 0.0), F0);

    vec3 numerator = D * G * F;
    float denom = 4.0 * max(dot(N, V), 0.0) * NdotL + 0.0001;
    vec3 specular = numerator / denom;

    vec3 kS = F;
    vec3 kD = (vec3(1.0) - kS) * (1.0 - metallic);
    return (kD * albedo / PI + specular) * radiance * NdotL;
}

vec3 PerturbNormal(vec3 N, vec3 worldPos, vec2 uv) {
    vec3 tangentNormal = texture(uNormalMap, uv).xyz * 2.0 - 1.0;
    tangentNormal.xy *= uNormalStrength;

    vec3 q1 = dFdx(worldPos);
    vec3 q2 = dFdy(worldPos);
    vec2 st1 = dFdx(uv);
    vec2 st2 = dFdy(uv);

    vec3 tRaw = q1 * st2.t - q2 * st1.t;
    if (length(tRaw) < 0.00001) return N;
    vec3 T = normalize(tRaw);
    vec3 bRaw = cross(N, T);
    if (length(bRaw) < 0.00001) return N;
    vec3 B = -normalize(bRaw);
    mat3 TBN = mat3(T, B, N);
    vec3 perturbed = TBN * tangentNormal;
    return (length(perturbed) > 0.00001) ? normalize(perturbed) : N;
}

float ComputeShadow(vec4 lightSpacePos, vec3 N, vec3 L) {
    if (uShadowsEnabled == 0 || uReceiveShadows == 0) return 0.0;
    vec3 projCoords = lightSpacePos.xyz / max(lightSpacePos.w, 0.0001);
    projCoords = projCoords * 0.5 + 0.5;

    if (projCoords.z > 1.0 || projCoords.x < 0.0 || projCoords.x > 1.0 || projCoords.y < 0.0 || projCoords.y > 1.0) {
        return 0.0;
    }

    float bias = max(0.004 * (1.0 - dot(N, L)), 0.0012);
    float currentDepth = projCoords.z - bias;

    // 3x3 PCF filter for soft real-time shadow edges on Android GPUs
    float shadow = 0.0;
    for (int x = -1; x <= 1; ++x) {
        for (int y = -1; y <= 1; ++y) {
            vec2 offset = vec2(float(x), float(y)) * uShadowTexelSize;
            float pcfDepth = texture(uShadowMap, projCoords.xy + offset).r;
            shadow += (currentDepth > pcfDepth) ? 1.0 : 0.0;
        }
    }
    return shadow / 9.0;
}

void main() {
    vec2 uv = vUv * uUvTiling;
    vec3 albedo = uBaseColor * vColor;
    if (uUseAlbedoMap != 0) {
        albedo *= texture(uAlbedoMap, uv).rgb;
    }

    if (uShadingMode == 1) {
        vec3 unlit = albedo + uEmissive;
        if (vIsSelected != 0) {
            vec3 V = normalize(uCameraPos - vWorldPos);
            float rim = pow(clamp(1.0 - max(dot(normalize(vWorldNormal), V), 0.0), 0.0001, 1.0), 3.0);
            unlit += vec3(0.98, 0.65, 0.14) * rim * 0.7;
        }
        fragColor = vec4(clamp(unlit, 0.0, 1.0), uAlpha);
        return;
    }

    vec3 N = normalize(vWorldNormal);
    if (uUseNormalMap != 0) {
        N = PerturbNormal(N, vWorldPos, uv);
    }
    vec3 V = normalize(uCameraPos - vWorldPos);
    float metallic = clamp(uMetallic, 0.0, 1.0);
    float roughness = clamp(uRoughness, 0.04, 1.0);

    vec3 F0 = mix(vec3(0.04), albedo, metallic);
    vec3 Lo = vec3(0.0);

    // Directional Light + PCF Shadow Mapping
    if (uHasDirLight != 0) {
        vec3 L = normalize(-uDirLightDir);
        float shadow = ComputeShadow(vLightSpacePos, N, L);
        vec3 radiance = uDirLightColor * uDirLightIntensity;
        Lo += (1.0 - shadow * 0.78) * EvaluateBRDF(N, V, L, radiance, albedo, metallic, roughness, F0);
    }

    // Point Lights
    for (int i = 0; i < MAX_POINT_LIGHTS; ++i) {
        if (i >= uPointLightCount) break;
        vec3 toLight = uPointPos[i] - vWorldPos;
        float dist = length(toLight);
        if (dist > uPointRange[i]) continue;
        vec3 L = toLight / max(dist, 0.0001);
        float falloff = clamp(1.0 - (dist / max(uPointRange[i], 0.01)), 0.0, 1.0);
        float atten = (falloff * falloff) / (1.0 + 0.18 * dist * dist);
        vec3 radiance = uPointColor[i] * uPointIntensity[i] * atten;
        Lo += EvaluateBRDF(N, V, L, radiance, albedo, metallic, roughness, F0);
    }

    // Spot Lights
    for (int i = 0; i < MAX_SPOT_LIGHTS; ++i) {
        if (i >= uSpotLightCount) break;
        vec3 toLight = uSpotPos[i] - vWorldPos;
        float dist = length(toLight);
        if (dist > uSpotRange[i]) continue;
        vec3 L = toLight / max(dist, 0.0001);
        float theta = dot(L, normalize(-uSpotDir[i]));
        float epsilon = max(uSpotInnerCos[i] - uSpotOuterCos[i], 0.0001);
        float cone = clamp((theta - uSpotOuterCos[i]) / epsilon, 0.0, 1.0);
        float falloff = clamp(1.0 - (dist / max(uSpotRange[i], 0.01)), 0.0, 1.0);
        float atten = cone * falloff * falloff / (1.0 + 0.12 * dist * dist);
        vec3 radiance = uSpotColor[i] * uSpotIntensity[i] * atten;
        Lo += EvaluateBRDF(N, V, L, radiance, albedo, metallic, roughness, F0);
    }

    // Hemisphere sky/ground ambient + subtle metallic IBL fake bounce
    float hemi = N.y * 0.5 + 0.5;
    vec3 skyBounce = mix(vec3(0.06, 0.08, 0.12), uAmbientColor, hemi);
    vec3 ambient = skyBounce * uAmbientIntensity * mix(albedo, vec3(1.0), metallic * 0.28);

    vec3 color = ambient + Lo + uEmissive;

    // Subtle selection rim outline in amber
    if (vIsSelected != 0) {
        float rim = pow(clamp(1.0 - max(dot(N, V), 0.0), 0.0001, 1.0), 3.2);
        color += vec3(0.98, 0.65, 0.14) * rim * 0.62;
    }

    // ACES-like filmic tone mapping + gamma correction
    color = color / (color + vec3(1.0));
    color = pow(clamp(color, 0.0001, 1.0), vec3(1.0 / 2.2));
    fragColor = vec4(color, uAlpha);
}
)";

// Line overlay shader (Grid, Axes, Gizmos, Light diamonds, Wireframe)
const char* kLineVertexShaderSrc = R"(#version 300 es
precision highp float;

layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec4 aColor;

uniform mat4 uModel;
uniform mat4 uViewProj;
uniform int uUseOverrideColor;
uniform vec4 uOverrideColor;

out vec4 vColor;
out vec3 vWorldPos;

void main() {
    vec4 worldPos = uModel * vec4(aPosition, 1.0);
    vWorldPos = worldPos.xyz;
    vColor = (uUseOverrideColor != 0) ? uOverrideColor : aColor;
    gl_Position = uViewProj * worldPos;
}
)";

const char* kLineFragmentShaderSrc = R"(#version 300 es
precision highp float;

in vec4 vColor;
in vec3 vWorldPos;

uniform int uEnableDistanceFade;
uniform float uFadeStart;
uniform float uFadeEnd;

out vec4 fragColor;

void main() {
    float alpha = vColor.a;
    if (uEnableDistanceFade != 0) {
        float dist = length(vWorldPos.xz);
        alpha *= 1.0 - smoothstep(uFadeStart, uFadeEnd, dist);
    }
    if (alpha < 0.01) discard;
    fragColor = vec4(vColor.rgb, alpha);
}
)";

} // namespace

Renderer::~Renderer() {
    Shutdown();
}

bool Renderer::Initialize() {
    Shutdown();
    QueryGlCapabilities();

    glEnable(GL_DEPTH_TEST);
    glDepthFunc(GL_LESS);
    glEnable(GL_CULL_FACE);
    glCullFace(GL_BACK);
    glFrontFace(GL_CCW);
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    glClearColor(0.055f, 0.068f, 0.095f, 1.0f);

    if (!BuildShaders()) {
        ASTA_LOGE("Renderer failed to compile Phase 2 shaders.");
        return false;
    }

    m_textures.InitializeBuiltins();
    m_shadowMap.Initialize(static_cast<i32>(m_shadowQuality));
    m_gpuMemTracker.SetShadowMap(m_shadowMap.GetGpuBytes(), m_shadowMap.IsValid() ? 2u : 0u);
    m_profiler.Initialize();

    if (!BuildBuiltinMeshes()) {
        ASTA_LOGE("Renderer failed to build built-in procedural meshes.");
        return false;
    }

    glViewport(0, 0, m_viewportWidth, m_viewportHeight);
    m_initialized = true;
    ASTA_LOGI("ASTA Renderer 0.3 ready (%s | %s | Shadow=%d | GpuTimer=%d)",
              m_gpuRenderer.c_str(), m_glVersion.c_str(), m_shadowMap.GetResolution(),
              m_profiler.IsGpuTimingSupported() ? 1 : 0);
    return true;
}

void Renderer::Shutdown() {
    m_profiler.Destroy();

    m_cubeMesh.Destroy();
    m_sphereMesh.Destroy();
    m_planeMesh.Destroy();
    m_cylinderMesh.Destroy();
    m_coneMesh.Destroy();
    m_skinnedHumanoidMesh.Destroy();
    if (m_terrainMesh.IsValid()) {
        m_gpuMemTracker.RemoveMeshBuffer(m_terrainMesh.GetStaticGpuBytes(), 4u);
        m_terrainMesh.Destroy();
    }
    m_terrainMeshBuilt = false;
    m_customMeshes.clear();

    m_gridMesh.Destroy();
    m_axesMesh.Destroy();
    m_gizmoTranslate.Destroy();
    m_gizmoRotate.Destroy();
    m_gizmoScale.Destroy();
    m_lightDiamond.Destroy();
    m_physicsDebugMesh.Destroy();

    m_shadowMap.Destroy();
    m_textures.ShutdownGpu();
    m_assetManager.Clear();
    m_gpuMemTracker.Reset();

    m_pbrShader.Destroy();
    m_shadowShader.Destroy();
    m_lineShader.Destroy();
    m_initialized = false;
}

void Renderer::OnResize(i32 width, i32 height) {
    m_viewportWidth = (width > 0) ? width : 1;
    m_viewportHeight = (height > 0) ? height : 1;
    if (m_initialized) {
        glViewport(0, 0, m_viewportWidth, m_viewportHeight);
    }
}

bool Renderer::RecompileShaders() {
    if (!m_initialized) return false;
    return BuildShaders();
}

void Renderer::SetShadowQuality(ShadowQuality quality) {
    m_shadowQuality = quality;
    if (m_initialized) {
        m_shadowMap.Resize(static_cast<i32>(quality));
        m_gpuMemTracker.SetShadowMap(m_shadowMap.GetGpuBytes(), m_shadowMap.IsValid() ? 2u : 0u);
    }
}

u32 Renderer::RegisterCustomObjMesh(const std::string& objSource) {
    const u64 hash = AssetManager::HashString(objSource);
    u32 existingId = 0;
    if (m_assetManager.FindMeshByHash(hash, existingId) &&
        m_customMeshes.find(existingId) != m_customMeshes.end()) {
        ASTA_LOGI("Reused cached OBJ mesh (id=%u, cacheHits=%u)", existingId, GetAssetCacheHits());
        return existingId;
    }

    Mesh mesh = Mesh::CreateFromObjSource(objSource);
    if (!mesh.IsValid()) {
        return 0;
    }
    const u32 id = m_nextCustomMeshId++;
    const u64 gpuBytes = mesh.GetStaticGpuBytes();
    m_gpuMemTracker.AddMeshBuffer(gpuBytes, 5u);
    m_assetManager.RegisterMesh(id, "OBJ_" + std::to_string(id), hash, gpuBytes, false);
    m_assetManager.AcquireMesh(id);
    m_customMeshes.emplace(id, std::move(mesh));
    return id;
}

u32 Renderer::RegisterCustomSkeletalMesh(const std::string& objSource) {
    const u64 hash = AssetManager::HashString("SKEL_" + objSource);
    u32 existingId = 0;
    if (m_assetManager.FindMeshByHash(hash, existingId) &&
        m_customMeshes.find(existingId) != m_customMeshes.end()) {
        return existingId;
    }

    Mesh mesh = Mesh::CreateFromSkeletalObjSource(objSource);
    if (!mesh.IsValid()) {
        return 0;
    }
    const u32 id = m_nextCustomMeshId++;
    const u64 gpuBytes = mesh.GetStaticGpuBytes();
    m_gpuMemTracker.AddMeshBuffer(gpuBytes, 5u);
    m_assetManager.RegisterMesh(id, "SKEL_" + std::to_string(id), hash, gpuBytes, false);
    m_assetManager.AcquireMesh(id);
    m_customMeshes.emplace(id, std::move(mesh));
    return id;
}

u32 Renderer::RegisterTextureRGBA(const std::string& name, const u8* rgba, i32 w, i32 h, bool isNormal) {
    if (!m_initialized) return 0;
    return m_textures.RegisterTextureRGBA(name, rgba, w, h, isNormal);
}

u32 Renderer::ReleaseUnusedAssets(const Scene& scene, const MaterialLibrary& materials) {
    std::unordered_set<u32> activeCustomMeshes;
    std::unordered_set<u32> activeTextureIds;

    for (const Entity& e : scene.GetEntities()) {
        if ((e.type == EntityType::CustomMesh || e.type == EntityType::SkinnedMesh) && e.customMeshId != 0) {
            activeCustomMeshes.insert(e.customMeshId);
        }
    }
    for (const MaterialAsset& m : materials.GetAll()) {
        if (m.albedoTextureId != 0) activeTextureIds.insert(m.albedoTextureId);
        if (m.normalTextureId != 0) activeTextureIds.insert(m.normalTextureId);
    }

    u32 freedCount = 0;
    const std::vector<u32> unusedMeshes = m_assetManager.CollectUnusedMeshes(activeCustomMeshes);
    for (u32 meshId : unusedMeshes) {
        auto it = m_customMeshes.find(meshId);
        if (it != m_customMeshes.end()) {
            m_gpuMemTracker.RemoveMeshBuffer(it->second.GetStaticGpuBytes(), 5u);
            m_customMeshes.erase(it);
            ++freedCount;
        }
    }

    std::vector<u32> candidateTextures;
    for (const auto& pair : m_textures.GetRecords()) {
        if (!pair.second.persistent && activeTextureIds.find(pair.first) == activeTextureIds.end()) {
            candidateTextures.push_back(pair.first);
        }
    }
    for (u32 texId : candidateTextures) {
        if (m_textures.RemoveTexture(texId)) {
            ++freedCount;
        }
    }

    if (freedCount > 0) {
        ASTA_LOGI("Released %u unused GPU assets.", freedCount);
    }
    return freedCount;
}

GpuMemorySnapshot Renderer::GetGpuMemorySnapshot() const {
    GpuMemorySnapshot snap = m_gpuMemTracker.GetSnapshot();
    snap.textureBytes = m_textures.GetTotalGpuBytes();
    snap.totalBytes = snap.meshBufferBytes + snap.instanceBufferBytes +
                      snap.textureBytes + snap.shadowMapBytes;
    if (snap.totalBytes > snap.peakBytes) {
        snap.peakBytes = snap.totalBytes;
    }
    return snap;
}

u64 Renderer::GetTotalGpuMemoryBytes() const {
    return GetGpuMemorySnapshot().totalBytes;
}

bool Renderer::BuildShaders() {
    const bool pbrOk = m_pbrShader.CompileFromSource(
        kPbrVertexShaderSrc, kPbrFragmentShaderSrc, "ASTA_PBRStandard");
    const bool shadowOk = m_shadowShader.CompileFromSource(
        kShadowVertexShaderSrc, kShadowFragmentShaderSrc, "ASTA_ShadowDepth");
    const bool lineOk = m_lineShader.CompileFromSource(
        kLineVertexShaderSrc, kLineFragmentShaderSrc, "ASTA_DebugLine");
    return pbrOk && shadowOk && lineOk;
}

bool Renderer::BuildBuiltinMeshes() {
    m_cubeMesh = Mesh::CreateCube(1.4f);
    m_sphereMesh = Mesh::CreateSphere(0.78f, 24, 16);
    m_planeMesh = Mesh::CreatePlane(14.0f, 1);
    m_cylinderMesh = Mesh::CreateCylinder(0.6f, 1.5f, 24);
    m_coneMesh = Mesh::CreateCone(0.68f, 1.6f, 24);
    m_skinnedHumanoidMesh = Mesh::CreateSkinnedHumanoid();

    m_gpuMemTracker.AddMeshBuffer(
        m_cubeMesh.GetStaticGpuBytes() + m_sphereMesh.GetStaticGpuBytes() +
        m_planeMesh.GetStaticGpuBytes() + m_cylinderMesh.GetStaticGpuBytes() +
        m_coneMesh.GetStaticGpuBytes() + m_skinnedHumanoidMesh.GetStaticGpuBytes(),
        30u
    );

    m_gridMesh = LineMesh::CreateGrid(16, 0.5f);
    m_axesMesh = LineMesh::CreateAxes(2.2f);
    m_gizmoTranslate = LineMesh::CreateGizmoTranslate(1.45f);
    m_gizmoRotate = LineMesh::CreateGizmoRotate(1.18f, 36);
    m_gizmoScale = LineMesh::CreateGizmoScale(1.35f);
    m_lightDiamond = LineMesh::CreateLightDiamond(0.28f);

    return m_cubeMesh.IsValid() && m_sphereMesh.IsValid() && m_planeMesh.IsValid() &&
           m_cylinderMesh.IsValid() && m_coneMesh.IsValid() && m_skinnedHumanoidMesh.IsValid();
}

void Renderer::QueryGlCapabilities() {
    const GLubyte* vendor = glGetString(GL_VENDOR);
    const GLubyte* renderer = glGetString(GL_RENDERER);
    const GLubyte* version = glGetString(GL_VERSION);
    const GLubyte* glsl = glGetString(GL_SHADING_LANGUAGE_VERSION);

    m_gpuVendor = vendor ? reinterpret_cast<const char*>(vendor) : "Unknown Vendor";
    m_gpuRenderer = renderer ? reinterpret_cast<const char*>(renderer) : "Unknown GPU";
    m_glVersion = version ? reinterpret_cast<const char*>(version) : "OpenGL ES 3.0";
    m_glslVersion = glsl ? reinterpret_cast<const char*>(glsl) : "GLSL ES 3.00";
}

const Mesh* Renderer::ResolveMesh(const Entity& entity) const {
    if (!entity.hasStaticMeshComponent) {
        return nullptr;
    }
    switch (entity.type) {
        case EntityType::Cube:     return &m_cubeMesh;
        case EntityType::Sphere:   return &m_sphereMesh;
        case EntityType::Plane:    return &m_planeMesh;
        case EntityType::Cylinder: return &m_cylinderMesh;
        case EntityType::Cone:     return &m_coneMesh;
        case EntityType::CustomMesh: {
            const auto it = m_customMeshes.find(entity.customMeshId);
            if (it != m_customMeshes.end() && it->second.IsValid()) {
                return &it->second;
            }
            return &m_cubeMesh;
        }
        case EntityType::SkinnedMesh: {
            if (entity.customMeshId != 0) {
                const auto it = m_customMeshes.find(entity.customMeshId);
                if (it != m_customMeshes.end() && it->second.IsValid()) {
                    return &it->second;
                }
            }
            return &m_skinnedHumanoidMesh;
        }
        default: return &m_cubeMesh;
    }
}

Vec3 Renderer::ComputeLightDirection(const Entity& lightEntity) const {
    const Mat4 rx = Mat4::RotateX(Radians(lightEntity.transform.rotationDeg.x));
    const Mat4 ry = Mat4::RotateY(Radians(lightEntity.transform.rotationDeg.y));
    const Mat4 rot = ry * rx;
    // Default forward pointing toward -Z tilted down
    const Vec4 dir = rot.TransformPoint({0.0f, 0.0f, -1.0f, 0.0f});
    const Vec3 out{dir.x, dir.y, dir.z};
    return out.LengthSq() > 1e-6f ? out.Normalized() : Vec3{-0.45f, -0.78f, -0.42f}.Normalized();
}

void Renderer::RenderFrame(
    const Scene& scene,
    const Camera& camera,
    const MaterialLibrary& materials,
    TransformTool activeTool,
    bool showGizmos,
    bool isPlaying,
    RenderStats& outStats,
    const PhysicsWorld* physicsWorld,
    const TerrainSystem* terrain,
    const VehiclePhysicsSystem* vehicleSystem,
    const AnimationSystem* animationSystem
) {
    outStats.drawCalls = 0;
    outStats.triangleCount = 0;
    outStats.lineCount = 0;
    outStats.lightCount = 0;
    outStats.shadowMapSize = static_cast<u32>(m_shadowMap.GetResolution());
    outStats.viewportWidth = m_viewportWidth;
    outStats.viewportHeight = m_viewportHeight;
    outStats.selectedEntityId = scene.GetSelectedEntityId();
    outStats.isPlaying = isPlaying;
    outStats.visibleObjects = 0;
    outStats.culledObjects = 0;
    outStats.batchCount = 0;
    outStats.instancedObjects = 0;
    outStats.dirtyTransformUpdates = scene.GetLastDirtyTransformUpdates();

    if (!m_initialized) return;

    m_profiler.BeginFrame();

    const bool terrainActive = (terrain != nullptr && terrain->IsEnabled());
    if (terrainActive && (!m_terrainMeshBuilt || !m_terrainMesh.IsValid())) {
        if (m_terrainMesh.IsValid()) {
            m_gpuMemTracker.RemoveMeshBuffer(m_terrainMesh.GetStaticGpuBytes(), 4u);
            m_terrainMesh.Destroy();
        }
        if (terrain->BuildTerrainMesh(m_terrainMesh)) {
            m_gpuMemTracker.AddMeshBuffer(m_terrainMesh.GetStaticGpuBytes(), 4u);
            m_terrainMeshBuilt = true;
        }
    }

    const Mat4 viewProj = camera.GetViewProjectionMatrix();
    const Vec3 cameraPos = camera.GetPosition();
    const u32 selectedId = scene.GetSelectedEntityId();
    const Frustum frustum = Frustum::FromViewProjection(viewProj);

    // Gather active lights & cull/bucket mesh entities in a single pass
    const Entity* dirLight = nullptr;
    std::array<const Entity*, 4> pointLights{};
    size_t pointLightCount = 0;
    std::array<const Entity*, 2> spotLights{};
    size_t spotLightCount = 0;

    m_shadowBatcher.Clear();
    m_pbrBatcher.Clear();
    const size_t entityCount = scene.GetEntities().size();
    m_shadowBatcher.Reserve(entityCount);
    m_pbrBatcher.Reserve(entityCount);

    std::vector<const Entity*> visibleMeshesFallback;
    if (!m_batchingEnabled) {
        visibleMeshesFallback.reserve(entityCount);
    }

    bool hasComponentGizmos = (scene.GetSelectedIds().size() > 1);
    for (const Entity& e : scene.GetEntities()) {
        if (!scene.IsEffectivelyVisible(e.id)) continue;

        if (e.camera.enabled || e.audio.enabled || e.character.enabled) {
            hasComponentGizmos = true;
        }

        if (e.hasLightComponent) {
            if (e.lightKind == LightKind::Directional && !dirLight) {
                dirLight = &e;
                ++outStats.lightCount;
            } else if (e.lightKind == LightKind::Point && pointLightCount < pointLights.size()) {
                pointLights[pointLightCount++] = &e;
                ++outStats.lightCount;
            } else if (e.lightKind == LightKind::Spot && spotLightCount < spotLights.size()) {
                spotLights[spotLightCount++] = &e;
                ++outStats.lightCount;
            }
        }

        const Mesh* mesh = ResolveMesh(e);
        if (!mesh || !mesh->IsValid()) continue;

        // When procedural Terrain heightfield is enabled, avoid z-fighting with a flat origin Floor plane.
        if (terrainActive && e.type == EntityType::Plane &&
            std::fabs(e.transform.position.y) < 0.05f &&
            std::fabs(e.transform.rotationDeg.x) < 0.5f &&
            std::fabs(e.transform.rotationDeg.z) < 0.5f) {
            continue;
        }

        const Mat4 world = scene.GetWorldMatrix(e.id);

        const bool isSkinned = (e.type == EntityType::SkinnedMesh);

        // Always keep shadow casters (off-screen objects can cast visible shadows).
        if (e.castShadows) {
            BatchKey sk{};
            sk.mesh = mesh;
            sk.materialId = 0;
            sk.skinEntityId = isSkinned ? e.id : 0u;
            sk.receiveShadows = false;
            sk.isTransparent = false;
            RenderInstanceItem si{};
            si.model = world;
            si.isSelected = 0.0f;
            si.entityId = e.id;
            m_shadowBatcher.Submit(sk, si);
        }

        // Real camera Frustum Culling (BoundingSphere fast-reject + Arvo AABB test)
        if (m_frustumCullingEnabled) {
            const BoundingBox localBox{mesh->GetBoundsMin(), mesh->GetBoundsMax()};
            if (!frustum.IsVisible(localBox, mesh->GetBoundingRadius(), world)) {
                ++outStats.culledObjects;
                continue;
            }
        }

        ++outStats.visibleObjects;

        if (m_batchingEnabled) {
            const MaterialAsset* mat = materials.Find(e.materialId);
            if (!mat) mat = materials.GetFallback();
            const u32 matId = mat ? mat->id : 0u;
            const bool isTransparent = (mat != nullptr && mat->alpha < 0.999f);

            BatchKey key{};
            key.mesh = mesh;
            key.materialId = matId;
            key.skinEntityId = isSkinned ? e.id : 0u;
            key.receiveShadows = e.receiveShadows;
            key.isTransparent = isTransparent;

            RenderInstanceItem item{};
            item.model = world;
            item.isSelected = (!isPlaying && scene.IsSelected(e.id)) ? 1.0f : 0.0f;
            item.entityId = e.id;
            if (isTransparent) {
                const Vec3 diff = world.GetTranslation() - cameraPos;
                item.distSqToCamera = diff.LengthSq();
            }
            m_pbrBatcher.Submit(key, item);
        } else {
            visibleMeshesFallback.push_back(&e);
        }
    }

    // Submit heightfield Terrain mesh into PBR + Shadow pipeline when active
    if (terrainActive && m_terrainMesh.IsValid() && m_batchingEnabled) {
        const Mat4 identity = Mat4::Identity();
        const BoundingBox terrainBox{m_terrainMesh.GetBoundsMin(), m_terrainMesh.GetBoundsMax()};
        if (!m_frustumCullingEnabled || frustum.IsVisible(terrainBox, m_terrainMesh.GetBoundingRadius(), identity)) {
            ++outStats.visibleObjects;
            const MaterialAsset* terrainMat = materials.Find(2u);
            if (!terrainMat) terrainMat = materials.GetFallback();
            BatchKey tKey{};
            tKey.mesh = &m_terrainMesh;
            tKey.materialId = terrainMat ? terrainMat->id : 0u;
            tKey.receiveShadows = true;
            tKey.isTransparent = false;
            RenderInstanceItem tItem{};
            tItem.model = identity;
            tItem.isSelected = 0.0f;
            tItem.entityId = 0;
            m_pbrBatcher.Submit(tKey, tItem);
        }
    }

    m_shadowBatcher.Finalize();
    if (m_batchingEnabled) {
        m_pbrBatcher.Finalize();
    }

    const bool shadowsActive = (dirLight != nullptr && dirLight->light.castShadows && m_shadowMap.IsValid() &&
                                m_renderMode != RenderMode::Unlit && m_renderMode != RenderMode::Wireframe);

    // ================= PASS 1: REAL-TIME SHADOW DEPTH MAP =================
    Vec3 dirLightDir{-0.45f, -0.78f, -0.42f};
    if (dirLight) {
        dirLightDir = ComputeLightDirection(*dirLight);
    }

    if (shadowsActive && m_shadowShader.IsValid()) {
        const Vec3 lightPos = -dirLightDir * 14.0f;
        const Mat4 lightView = Mat4::LookAt(lightPos, {0.0f, 0.0f, 0.0f}, {0.0f, 1.0f, 0.0f});
        const Mat4 lightProj = Mat4::Ortho(-8.5f, 8.5f, -8.5f, 8.5f, 1.0f, 34.0f);
        m_shadowMap.SetLightSpaceMatrix(lightProj * lightView);

        m_shadowMap.BeginPass();
        m_shadowShader.Bind();
        m_shadowShader.SetMat4("uLightSpaceMatrix", m_shadowMap.GetLightSpaceMatrix());

        if (m_batchingEnabled) {
            for (const RenderBatch& batch : m_shadowBatcher.GetOpaqueBatches()) {
                const u32 count = static_cast<u32>(batch.items.size());
                if (count >= 2) {
                    m_shadowBatcher.PackBatch(batch, m_instanceModelsScratch, m_instanceSelectedScratch);
                    m_shadowShader.SetInt("uUseInstancing", 1);
                    m_shadowShader.SetInt("uUseSkinning", 0);
                    batch.key.mesh->DrawTrianglesInstanced(
                        m_instanceModelsScratch.data(),
                        m_instanceSelectedScratch.data(),
                        count,
                        &m_gpuMemTracker
                    );
                    ++outStats.drawCalls;
                } else if (count == 1) {
                    m_shadowShader.SetInt("uUseInstancing", 0);
                    m_shadowShader.SetMat4("uModel", batch.items[0].model);
                    const Entity* skinEnt = (batch.key.skinEntityId != 0)
                        ? scene.FindEntity(batch.key.skinEntityId)
                        : nullptr;
                    if (skinEnt && skinEnt->anim.enabled && skinEnt->anim.activeBoneCount > 0) {
                        m_shadowShader.SetInt("uUseSkinning", 1);
                        m_shadowShader.SetMat4Array(
                            "uBoneMatrices[0]",
                            skinEnt->anim.skinMatrices.data(),
                            static_cast<i32>(std::min<u32>(skinEnt->anim.activeBoneCount, kMaxSkinBones))
                        );
                    } else {
                        m_shadowShader.SetInt("uUseSkinning", 0);
                    }
                    batch.key.mesh->DrawTriangles();
                    ++outStats.drawCalls;
                }
            }
        } else {
            m_shadowShader.SetInt("uUseInstancing", 0);
            for (const Entity& e : scene.GetEntities()) {
                if (!scene.IsEffectivelyVisible(e.id) || !e.castShadows) continue;
                const Mesh* mesh = ResolveMesh(e);
                if (!mesh || !mesh->IsValid()) continue;
                m_shadowShader.SetMat4("uModel", scene.GetWorldMatrix(e.id));
                if (e.type == EntityType::SkinnedMesh && e.anim.enabled && e.anim.activeBoneCount > 0) {
                    m_shadowShader.SetInt("uUseSkinning", 1);
                    m_shadowShader.SetMat4Array(
                        "uBoneMatrices[0]",
                        e.anim.skinMatrices.data(),
                        static_cast<i32>(std::min<u32>(e.anim.activeBoneCount, kMaxSkinBones))
                    );
                } else {
                    m_shadowShader.SetInt("uUseSkinning", 0);
                }
                mesh->DrawTriangles();
                ++outStats.drawCalls;
            }
        }
        Shader::Unbind();
        m_shadowMap.EndPass(m_viewportWidth, m_viewportHeight);
    }

    // ================= PASS 2: MAIN FORWARD PBR PASS =================
    glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

    const bool drawSolid = (m_renderMode != RenderMode::Wireframe);
    const bool drawWire = (m_renderMode == RenderMode::Wireframe || m_renderMode == RenderMode::LitWire);

    auto bindMaterial = [&](const MaterialAsset* mat) {
        if (!mat) return;
        m_pbrShader.SetVec3("uBaseColor", mat->baseColor);
        m_pbrShader.SetFloat("uMetallic", mat->metallic);
        m_pbrShader.SetFloat("uRoughness", mat->roughness);
        m_pbrShader.SetFloat("uNormalStrength", mat->normalStrength);
        m_pbrShader.SetVec3("uEmissive", mat->emissive);
        m_pbrShader.SetFloat("uUvTiling", mat->uvTiling);
        m_pbrShader.SetFloat("uAlpha", mat->alpha);

        const Texture* albedoTex = m_textures.GetTexture(mat->albedoTextureId);
        if (albedoTex) {
            albedoTex->Bind(0);
            m_pbrShader.SetInt("uAlbedoMap", 0);
            m_pbrShader.SetInt("uUseAlbedoMap", 1);
        } else if (mat->useCheckerPattern) {
            m_textures.GetChecker().Bind(0);
            m_pbrShader.SetInt("uAlbedoMap", 0);
            m_pbrShader.SetInt("uUseAlbedoMap", 1);
        } else {
            m_textures.GetDefaultWhite().Bind(0);
            m_pbrShader.SetInt("uAlbedoMap", 0);
            m_pbrShader.SetInt("uUseAlbedoMap", 0);
        }

        const Texture* normalTex = m_textures.GetTexture(mat->normalTextureId);
        if (normalTex) {
            normalTex->Bind(1);
            m_pbrShader.SetInt("uNormalMap", 1);
            m_pbrShader.SetInt("uUseNormalMap", 1);
        } else {
            m_textures.GetDefaultNormal().Bind(1);
            m_pbrShader.SetInt("uNormalMap", 1);
            m_pbrShader.SetInt("uUseNormalMap", 0);
        }
    };

    if (drawSolid && m_pbrShader.IsValid()) {
        if (drawWire) {
            glEnable(GL_POLYGON_OFFSET_FILL);
            glPolygonOffset(1.0f, 1.0f);
        }

        m_pbrShader.Bind();
        m_pbrShader.SetMat4("uViewProj", viewProj);
        m_pbrShader.SetMat4("uLightSpaceMatrix", m_shadowMap.GetLightSpaceMatrix());
        m_pbrShader.SetVec3("uCameraPos", cameraPos);
        m_pbrShader.SetInt("uShadingMode", m_renderMode == RenderMode::Unlit ? 1 : 0);

        m_pbrShader.SetVec3("uAmbientColor", scene.GetAmbientColor());
        m_pbrShader.SetFloat("uAmbientIntensity", scene.GetAmbientIntensity());

        m_pbrShader.SetInt("uShadowsEnabled", shadowsActive ? 1 : 0);
        if (shadowsActive) {
            m_shadowMap.BindDepthTexture(2);
            m_pbrShader.SetInt("uShadowMap", 2);
            m_pbrShader.SetFloat("uShadowTexelSize", 1.0f / static_cast<f32>(m_shadowMap.GetResolution()));
        }

        // Upload Directional Light
        m_pbrShader.SetInt("uHasDirLight", dirLight ? 1 : 0);
        if (dirLight) {
            m_pbrShader.SetVec3("uDirLightDir", dirLightDir);
            m_pbrShader.SetVec3("uDirLightColor", dirLight->light.color);
            m_pbrShader.SetFloat("uDirLightIntensity", dirLight->light.intensity);
        }

        // Upload Point Lights using static uniform name tables (zero string allocs)
        static const char* kPointPosNames[4] = {"uPointPos[0]", "uPointPos[1]", "uPointPos[2]", "uPointPos[3]"};
        static const char* kPointColorNames[4] = {"uPointColor[0]", "uPointColor[1]", "uPointColor[2]", "uPointColor[3]"};
        static const char* kPointIntensityNames[4] = {"uPointIntensity[0]", "uPointIntensity[1]", "uPointIntensity[2]", "uPointIntensity[3]"};
        static const char* kPointRangeNames[4] = {"uPointRange[0]", "uPointRange[1]", "uPointRange[2]", "uPointRange[3]"};
        m_pbrShader.SetInt("uPointLightCount", static_cast<i32>(pointLightCount));
        for (size_t i = 0; i < pointLightCount; ++i) {
            const Entity* pt = pointLights[i];
            m_pbrShader.SetVec3(kPointPosNames[i], scene.GetWorldMatrix(pt->id).GetTranslation());
            m_pbrShader.SetVec3(kPointColorNames[i], pt->light.color);
            m_pbrShader.SetFloat(kPointIntensityNames[i], pt->light.intensity);
            m_pbrShader.SetFloat(kPointRangeNames[i], pt->light.range);
        }

        // Upload Spot Lights using static uniform name tables (zero string allocs)
        static const char* kSpotPosNames[2] = {"uSpotPos[0]", "uSpotPos[1]"};
        static const char* kSpotDirNames[2] = {"uSpotDir[0]", "uSpotDir[1]"};
        static const char* kSpotColorNames[2] = {"uSpotColor[0]", "uSpotColor[1]"};
        static const char* kSpotIntensityNames[2] = {"uSpotIntensity[0]", "uSpotIntensity[1]"};
        static const char* kSpotRangeNames[2] = {"uSpotRange[0]", "uSpotRange[1]"};
        static const char* kSpotInnerNames[2] = {"uSpotInnerCos[0]", "uSpotInnerCos[1]"};
        static const char* kSpotOuterNames[2] = {"uSpotOuterCos[0]", "uSpotOuterCos[1]"};
        m_pbrShader.SetInt("uSpotLightCount", static_cast<i32>(spotLightCount));
        for (size_t i = 0; i < spotLightCount; ++i) {
            const Entity* sp = spotLights[i];
            m_pbrShader.SetVec3(kSpotPosNames[i], scene.GetWorldMatrix(sp->id).GetTranslation());
            m_pbrShader.SetVec3(kSpotDirNames[i], ComputeLightDirection(*sp));
            m_pbrShader.SetVec3(kSpotColorNames[i], sp->light.color);
            m_pbrShader.SetFloat(kSpotIntensityNames[i], sp->light.intensity);
            m_pbrShader.SetFloat(kSpotRangeNames[i], sp->light.range);
            m_pbrShader.SetFloat(kSpotInnerNames[i], std::cos(Radians(sp->light.innerConeDeg)));
            m_pbrShader.SetFloat(kSpotOuterNames[i], std::cos(Radians(sp->light.outerConeDeg)));
        }

        if (m_batchingEnabled) {
            outStats.batchCount = m_pbrBatcher.GetTotalBatchCount();
            u32 lastMatId = 0xFFFFFFFFu;

            auto renderBatchList = [&](const std::vector<RenderBatch>& batches) {
                for (const RenderBatch& batch : batches) {
                    const u32 count = static_cast<u32>(batch.items.size());
                    if (count == 0) continue;

                    if (batch.key.materialId != lastMatId) {
                        const MaterialAsset* mat = materials.Find(batch.key.materialId);
                        if (!mat) mat = materials.GetFallback();
                        bindMaterial(mat);
                        lastMatId = batch.key.materialId;
                    }
                    m_pbrShader.SetInt("uReceiveShadows", batch.key.receiveShadows ? 1 : 0);

                    if (count >= 2) {
                        m_pbrBatcher.PackBatch(batch, m_instanceModelsScratch, m_instanceSelectedScratch);
                        m_pbrShader.SetInt("uUseInstancing", 1);
                        m_pbrShader.SetInt("uUseSkinning", 0);
                        batch.key.mesh->DrawTrianglesInstanced(
                            m_instanceModelsScratch.data(),
                            m_instanceSelectedScratch.data(),
                            count,
                            &m_gpuMemTracker
                        );
                        ++outStats.drawCalls;
                        outStats.instancedObjects += count;
                    } else {
                        m_pbrShader.SetInt("uUseInstancing", 0);
                        m_pbrShader.SetMat4("uModel", batch.items[0].model);
                        m_pbrShader.SetInt("uIsSelected", batch.items[0].isSelected > 0.5f ? 1 : 0);
                        const Entity* skinEnt = (batch.key.skinEntityId != 0)
                            ? scene.FindEntity(batch.key.skinEntityId)
                            : nullptr;
                        if (skinEnt && skinEnt->anim.enabled && skinEnt->anim.activeBoneCount > 0) {
                            m_pbrShader.SetInt("uUseSkinning", 1);
                            m_pbrShader.SetMat4Array(
                                "uBoneMatrices[0]",
                                skinEnt->anim.skinMatrices.data(),
                                static_cast<i32>(std::min<u32>(skinEnt->anim.activeBoneCount, kMaxSkinBones))
                            );
                        } else {
                            m_pbrShader.SetInt("uUseSkinning", 0);
                        }
                        batch.key.mesh->DrawTriangles();
                        ++outStats.drawCalls;
                    }
                    outStats.triangleCount += batch.key.mesh->GetTriangleCount() * count;
                }
            };

            // Opaque pass (depth write enabled, sorted by material)
            renderBatchList(m_pbrBatcher.GetOpaqueBatches());

            // Transparent pass (sorted back-to-front, depth write disabled)
            if (!m_pbrBatcher.GetTransparentBatches().empty()) {
                glDepthMask(GL_FALSE);
                renderBatchList(m_pbrBatcher.GetTransparentBatches());
                glDepthMask(GL_TRUE);
            }
        } else {
            // Unbatched direct draw path for A/B profiling comparison
            m_pbrShader.SetInt("uUseInstancing", 0);
            for (const Entity* ePtr : visibleMeshesFallback) {
                const Entity& e = *ePtr;
                const Mesh* mesh = ResolveMesh(e);
                if (!mesh || !mesh->IsValid()) continue;

                const MaterialAsset* mat = materials.Find(e.materialId);
                if (!mat) mat = materials.GetFallback();

                m_pbrShader.SetMat4("uModel", scene.GetWorldMatrix(e.id));
                m_pbrShader.SetInt("uIsSelected", (!isPlaying && scene.IsSelected(e.id)) ? 1 : 0);
                m_pbrShader.SetInt("uReceiveShadows", e.receiveShadows ? 1 : 0);
                if (e.type == EntityType::SkinnedMesh && e.anim.enabled && e.anim.activeBoneCount > 0) {
                    m_pbrShader.SetInt("uUseSkinning", 1);
                    m_pbrShader.SetMat4Array(
                        "uBoneMatrices[0]",
                        e.anim.skinMatrices.data(),
                        static_cast<i32>(std::min<u32>(e.anim.activeBoneCount, kMaxSkinBones))
                    );
                } else {
                    m_pbrShader.SetInt("uUseSkinning", 0);
                }
                bindMaterial(mat);

                mesh->DrawTriangles();
                ++outStats.drawCalls;
                ++outStats.batchCount;
                outStats.triangleCount += mesh->GetTriangleCount();
            }
        }

        Shader::Unbind();
        if (drawWire) {
            glDisable(GL_POLYGON_OFFSET_FILL);
        }
    }

    // ================= PASS 3: GRID, AXES, WIREFRAME, LIGHT MARKERS & GIZMOS =================
    if (m_lineShader.IsValid()) {
        m_lineShader.Bind();
        m_lineShader.SetMat4("uViewProj", viewProj);

        const Mat4 identity = Mat4::Identity();
        m_lineShader.SetMat4("uModel", identity);
        m_lineShader.SetInt("uUseOverrideColor", 0);

        if (m_showGrid && m_gridMesh.IsValid() && !isPlaying) {
            m_lineShader.SetInt("uEnableDistanceFade", 1);
            m_lineShader.SetFloat("uFadeStart", 3.5f);
            m_lineShader.SetFloat("uFadeEnd", 8.2f);
            m_gridMesh.Draw();
            ++outStats.drawCalls;
            outStats.lineCount += m_gridMesh.GetLineCount();
        }

        if (m_showAxes && m_axesMesh.IsValid() && !isPlaying) {
            m_lineShader.SetInt("uEnableDistanceFade", 0);
            m_axesMesh.Draw();
            ++outStats.drawCalls;
            outStats.lineCount += m_axesMesh.GetLineCount();
        }

        if (drawWire) {
            m_lineShader.SetInt("uEnableDistanceFade", 0);
            m_lineShader.SetInt("uUseOverrideColor", 1);
            const Vec4 wireCol = (m_renderMode == RenderMode::Wireframe)
                ? Vec4{0.22f, 0.74f, 0.97f, 0.96f}
                : Vec4{0.50f, 0.85f, 1.00f, 0.45f};

            for (const Entity& e : scene.GetEntities()) {
                if (!scene.IsEffectivelyVisible(e.id)) continue;
                const Mesh* mesh = ResolveMesh(e);
                if (!mesh || !mesh->IsValid()) continue;
                const Mat4 world = scene.GetWorldMatrix(e.id);
                if (m_frustumCullingEnabled) {
                    const BoundingBox localBox{mesh->GetBoundsMin(), mesh->GetBoundsMax()};
                    if (!frustum.IsVisible(localBox, mesh->GetBoundingRadius(), world)) continue;
                }
                const Vec4 entityCol = (scene.IsSelected(e.id) && !isPlaying)
                    ? Vec4{0.98f, 0.65f, 0.14f, 0.95f}
                    : wireCol;
                m_lineShader.SetVec4("uOverrideColor", entityCol);
                m_lineShader.SetMat4("uModel", world);
                mesh->DrawWireframe();
                ++outStats.drawCalls;
                outStats.lineCount += mesh->GetWireframeLineCount();
            }
        }

        // Light markers in Editor mode
        if (!isPlaying && m_lightDiamond.IsValid()) {
            m_lineShader.SetInt("uEnableDistanceFade", 0);
            m_lineShader.SetInt("uUseOverrideColor", 1);
            for (const Entity& e : scene.GetEntities()) {
                if (!scene.IsEffectivelyVisible(e.id)) continue;
                if (!e.hasLightComponent) {
                    continue;
                }
                const Vec4 markerColor = scene.IsSelected(e.id)
                    ? Vec4{1.0f, 0.92f, 0.45f, 1.0f}
                    : Vec4{e.light.color.x, e.light.color.y, e.light.color.z, 0.95f};
                m_lineShader.SetVec4("uOverrideColor", markerColor);
                m_lineShader.SetMat4("uModel", Mat4::Translate(scene.GetWorldMatrix(e.id).GetTranslation()));
                m_lightDiamond.Draw();
                ++outStats.drawCalls;
                outStats.lineCount += m_lightDiamond.GetLineCount();
            }
        }

        // Selected entity 3D Transform Gizmo (always visible on top of scene)
        if (!isPlaying && showGizmos && selectedId != 0) {
            const Entity* sel = scene.FindEntity(selectedId);
            if (sel && (sel->type != EntityType::Group || sel->hasStaticMeshComponent || sel->hasLightComponent || sel->camera.enabled || sel->audio.enabled) && scene.IsEffectivelyVisible(sel->id)) {
                glDisable(GL_DEPTH_TEST);
                const Vec3 pos = scene.GetWorldMatrix(sel->id).GetTranslation();
                m_lineShader.SetInt("uEnableDistanceFade", 0);
                m_lineShader.SetInt("uUseOverrideColor", 0);
                m_lineShader.SetMat4("uModel", Mat4::Translate(pos));

                if (activeTool == TransformTool::Rotate && m_gizmoRotate.IsValid()) {
                    m_gizmoRotate.Draw();
                    ++outStats.drawCalls;
                    outStats.lineCount += m_gizmoRotate.GetLineCount();
                } else if (activeTool == TransformTool::Scale && m_gizmoScale.IsValid()) {
                    m_gizmoScale.Draw();
                    ++outStats.drawCalls;
                    outStats.lineCount += m_gizmoScale.GetLineCount();
                } else if (m_gizmoTranslate.IsValid()) {
                    m_gizmoTranslate.Draw();
                    ++outStats.drawCalls;
                    outStats.lineCount += m_gizmoTranslate.GetLineCount();
                }
                glEnable(GL_DEPTH_TEST);
            }
        }

        // Physics, Vehicle, Animation Skeleton & Component Debug Visualization
        if ((m_showPhysicsDebug && physicsWorld != nullptr) ||
            (m_showVehicleDebug && vehicleSystem != nullptr) ||
            (m_showSkeletonDebug && animationSystem != nullptr) ||
            (!isPlaying && hasComponentGizmos)) {
            m_physicsDebugLinesScratch.clear();
            if (m_showPhysicsDebug && physicsWorld != nullptr) {
                physicsWorld->BuildDebugLines(scene, terrain, m_physicsDebugLinesScratch);
            }
            if (m_showVehicleDebug && vehicleSystem != nullptr) {
                vehicleSystem->BuildDebugLines(scene, m_physicsDebugLinesScratch);
            }
            if (m_showSkeletonDebug && animationSystem != nullptr) {
                animationSystem->BuildDebugLines(scene, m_physicsDebugLinesScratch);
            }
            if (!isPlaying && hasComponentGizmos) {
                CharacterController::BuildComponentDebugLines(scene, m_physicsDebugLinesScratch);
            }
            if (!m_physicsDebugLinesScratch.empty()) {
                m_physicsDebugVertsScratch.clear();
                m_physicsDebugVertsScratch.reserve(m_physicsDebugLinesScratch.size() * 2);
                for (const PhysicsDebugLine& dl : m_physicsDebugLinesScratch) {
                    m_physicsDebugVertsScratch.push_back({dl.a, dl.color});
                    m_physicsDebugVertsScratch.push_back({dl.b, dl.color});
                }
                if (m_physicsDebugMesh.UpdateDynamic(m_physicsDebugVertsScratch)) {
                    m_lineShader.SetInt("uEnableDistanceFade", 0);
                    m_lineShader.SetInt("uUseOverrideColor", 0);
                    m_lineShader.SetMat4("uModel", identity);
                    m_physicsDebugMesh.Draw();
                    ++outStats.drawCalls;
                    outStats.lineCount += m_physicsDebugMesh.GetLineCount();
                }
            }
        }

        Shader::Unbind();
    }

    m_profiler.EndFrame();
    outStats.cpuFrameTimeMs = m_profiler.GetCpuFrameTimeMs();
    outStats.gpuFrameTimeMs = m_profiler.GetGpuFrameTimeMs();
    outStats.gpuMemoryKb = static_cast<u32>(GetTotalGpuMemoryBytes() / 1024ULL);
    outStats.assetCacheHits = GetAssetCacheHits();

    // Throttle GL error polling (every 60 frames) so mobile tile-based GPUs avoid pipeline stalls.
    ++m_frameCounter;
    if (m_frameCounter % 60 == 1) {
        GLenum err = glGetError();
        while (err != GL_NO_ERROR) {
            m_lastGlError = static_cast<u32>(err);
            ++m_glErrorCount;
            ASTA_LOGE("OpenGL ES error detected: 0x%x (total=%u)", m_lastGlError, m_glErrorCount);
            err = glGetError();
        }
    }
}

} // namespace asta
