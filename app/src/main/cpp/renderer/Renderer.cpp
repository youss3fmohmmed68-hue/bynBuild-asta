#include "renderer/Renderer.h"
#include "character/CharacterController.h"
#include "core/Log.h"
#include "math/Frustum.h"
#include <EGL/egl.h>
#include <GLES3/gl3.h>
#include <array>
#include <cmath>
#include <unordered_set>
#include <vector>

namespace {
inline bool HasCurrentEglContext() {
    return eglGetCurrentContext() != EGL_NO_CONTEXT;
}
} // namespace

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
uniform mat4 uBoneMatrices[48];

void main() {
    mat4 modelMat = (uUseInstancing != 0)
        ? mat4(aInstCol0, aInstCol1, aInstCol2, aInstCol3)
        : uModel;
    vec4 localPos = vec4(aPosition, 1.0);
    if (uUseSkinning != 0) {
        float wSum = aBoneWeights.x + aBoneWeights.y + aBoneWeights.z + aBoneWeights.w;
        if (wSum > 0.0001) {
            vec4 wn = aBoneWeights / wSum;
            int b0 = clamp(int(aBoneIndices.x + 0.5), 0, 47);
            int b1 = clamp(int(aBoneIndices.y + 0.5), 0, 47);
            int b2 = clamp(int(aBoneIndices.z + 0.5), 0, 47);
            int b3 = clamp(int(aBoneIndices.w + 0.5), 0, 47);
            mat4 skinMat = uBoneMatrices[b0] * wn.x +
                           uBoneMatrices[b1] * wn.y +
                           uBoneMatrices[b2] * wn.z +
                           uBoneMatrices[b3] * wn.w;
            localPos = skinMat * localPos;
        }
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
uniform mat4 uBoneMatrices[48];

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
        float wSum = aBoneWeights.x + aBoneWeights.y + aBoneWeights.z + aBoneWeights.w;
        if (wSum > 0.0001) {
            vec4 wn = aBoneWeights / wSum;
            int b0 = clamp(int(aBoneIndices.x + 0.5), 0, 47);
            int b1 = clamp(int(aBoneIndices.y + 0.5), 0, 47);
            int b2 = clamp(int(aBoneIndices.z + 0.5), 0, 47);
            int b3 = clamp(int(aBoneIndices.w + 0.5), 0, 47);
            mat4 skinMat = uBoneMatrices[b0] * wn.x +
                           uBoneMatrices[b1] * wn.y +
                           uBoneMatrices[b2] * wn.z +
                           uBoneMatrices[b3] * wn.w;
            localPos = skinMat * localPos;
            vec3 sn = mat3(skinMat) * localNormal;
            if (length(sn) > 0.0001) localNormal = normalize(sn);
        }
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
uniform int uShadingMode; // 0 = Lit PBR, 1 = Unlit, 2 = Detail Lighting, 3 = Material Preview
uniform float uExposureEV;

// Material uniforms
uniform vec3 uBaseColor;
uniform float uMetallic;
uniform float uRoughness;
uniform float uNormalStrength;
uniform vec3 uEmissive;
uniform float uUvTiling;
uniform float uAlpha;
uniform float uAlphaCutoff;
uniform int uUseAlbedoMap;
uniform int uUseNormalMap;
uniform int uUseMetallicRoughnessMap;
uniform int uUseOcclusionMap;
uniform int uUseEmissiveMap;
uniform int uUseWorldChecker;
uniform sampler2D uAlbedoMap;
uniform sampler2D uNormalMap;
uniform sampler2D uMetallicRoughnessMap;
uniform sampler2D uOcclusionMap;
uniform sampler2D uEmissiveMap;

// Shadow uniforms
uniform int uShadowsEnabled;
uniform int uReceiveShadows;
uniform sampler2D uShadowMap;
uniform float uShadowTexelSize;

// Exponential Height Fog & Atmosphere Horizon Sync
uniform int uFogEnabled;
uniform vec3 uFogColor;
uniform vec3 uHorizonColor;
uniform float uFogDensity;
uniform float uFogStartDist;
uniform float uFogFalloff;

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

float ComputeWorldChecker(vec2 worldXZ, float tiling, out float seamMask) {
    vec2 coord = worldXZ * max(tiling, 0.1) * 0.78;
    vec2 w = fwidth(coord) + vec2(0.001);
    vec2 i = 2.0 * (
        abs(fract((coord - 0.5 * w) * 0.5) - 0.5) -
        abs(fract((coord + 0.5 * w) * 0.5) - 0.5)
    ) / w;
    float checker = 0.5 - 0.5 * i.x * i.y;

    // Subtle crisp tile bevel near camera, fading out smoothly with distance
    vec2 gridDist = abs(fract(coord - 0.5) - 0.5) / max(w, vec2(0.001));
    float line = 1.0 - clamp(min(gridDist.x, gridDist.y), 0.0, 1.0);
    float distFade = 1.0 - smoothstep(0.08, 0.38, max(w.x, w.y));
    seamMask = line * distFade;
    return checker;
}

void main() {
    vec2 uv = vUv * uUvTiling;
    vec4 baseSample = vec4(1.0);
    vec3 albedo = uBaseColor * vColor;
    if (uUseWorldChecker != 0) {
        float seamMask = 0.0;
        float checker = ComputeWorldChecker(vWorldPos.xz, uUvTiling, seamMask);
        vec3 lightTile = albedo * vec3(0.95, 0.93, 0.89);
        vec3 darkTile  = albedo * vec3(0.76, 0.74, 0.70);
        albedo = mix(darkTile, lightTile, checker);
        albedo = mix(albedo, albedo * 0.74, seamMask * 0.28);
    } else if (uUseAlbedoMap != 0) {
        baseSample = texture(uAlbedoMap, uv);
        if (uAlphaCutoff > 0.0 && baseSample.a < uAlphaCutoff) discard;
        // Convert sRGB albedo texture to linear space for accurate PBR lighting
        albedo *= pow(max(baseSample.rgb, vec3(0.0001)), vec3(2.2));
    }

    vec3 emissiveTerm = uEmissive;
    if (uUseEmissiveMap != 0) {
        vec3 emTex = pow(max(texture(uEmissiveMap, uv).rgb, vec3(0.0001)), vec3(2.2));
        emissiveTerm = (length(uEmissive) > 0.001) ? (emTex * uEmissive) : emTex;
    }

    if (uShadingMode == 1) {
        vec3 unlit = albedo + emissiveTerm;
        if (vIsSelected != 0) {
            vec3 V = normalize(uCameraPos - vWorldPos);
            float rim = pow(clamp(1.0 - max(dot(normalize(vWorldNormal), V), 0.0), 0.0001, 1.0), 3.0);
            unlit += vec3(0.98, 0.65, 0.14) * rim * 0.7;
        }
        fragColor = vec4(clamp(unlit, 0.0, 1.0), uAlpha * baseSample.a);
        return;
    }

    if (uShadingMode == 2) {
        // Detail Lighting: neutral matte albedo so shadows, normals & light attenuation stand out
        albedo = vec3(0.72);
    }

    vec3 N = normalize(vWorldNormal);
    if (uUseNormalMap != 0) {
        N = PerturbNormal(N, vWorldPos, uv);
    }
    vec3 V = normalize(uCameraPos - vWorldPos);
    float metallic = clamp(uMetallic, 0.0, 1.0);
    float roughness = clamp(uRoughness, 0.04, 1.0);
    if (uUseMetallicRoughnessMap != 0) {
        vec3 orm = texture(uMetallicRoughnessMap, uv).rgb;
        roughness = clamp(roughness * orm.g, 0.04, 1.0);
        metallic = clamp(metallic * orm.b, 0.0, 1.0);
    }
    float ao = (uUseOcclusionMap != 0) ? clamp(texture(uOcclusionMap, uv).r, 0.05, 1.0) : 1.0;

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

    // Hemisphere sky/ground ambient + subtle metallic IBL bounce modulated by AO
    float hemi = N.y * 0.5 + 0.5;
    vec3 skyBounce = mix(vec3(0.08, 0.10, 0.14), uAmbientColor, hemi);
    vec3 ambient = skyBounce * uAmbientIntensity * mix(albedo, vec3(1.0), metallic * 0.28) * ao;

    vec3 color = ambient + Lo + emissiveTerm;

    // Subtle selection rim outline in amber
    if (vIsSelected != 0) {
        float rim = pow(clamp(1.0 - max(dot(N, V), 0.0), 0.0001, 1.0), 3.2);
        color += vec3(0.98, 0.65, 0.14) * rim * 0.62;
    }

    // Apply camera EV exposure before ACES-like filmic tone mapping + gamma correction
    float expScale = pow(2.0, clamp(uExposureEV, -3.0, 3.0));
    color *= expScale;
    color = color / (color + vec3(1.0));
    color = pow(clamp(color, 0.0001, 1.0), vec3(1.0 / 2.2));

    // Exponential Height & Distance Atmospheric Fog synced with Sky Horizon (skip in MaterialPreview mode)
    if (uFogEnabled != 0 && uShadingMode != 3) {
        vec3 rayVec = vWorldPos - uCameraPos;
        float dist = length(rayVec);
        float fogDist = max(dist - uFogStartDist, 0.0);
        float heightAtten = exp(-max(vWorldPos.y, 0.0) * max(uFogFalloff, 0.05) * 0.16);
        float fogFactor = 1.0 - exp(-fogDist * uFogDensity * heightAtten);
        fogFactor = clamp(max(fogFactor, smoothstep(320.0, 860.0, dist)), 0.0, 1.0);
        vec3 fogTarget = mix(uHorizonColor, uFogColor, 0.45);
        if (uHasDirLight != 0) {
            float scatter = pow(max(dot(normalize(rayVec), normalize(-uDirLightDir)), 0.0), 8.0);
            fogTarget += uDirLightColor * scatter * 0.14;
        }
        color = mix(color, clamp(fogTarget, 0.0, 1.0), fogFactor);
    }

    fragColor = vec4(color, uAlpha);
}
)";

// Pass 0: Atmospheric Sky + Solar Corona + Procedural 3D Volumetric-Style Cumulus Clouds
const char* kSkyVertexShaderSrc = R"(#version 300 es
precision highp float;

layout(location = 0) in vec2 aPos;

out vec2 vNdc;

void main() {
    vNdc = aPos;
    gl_Position = vec4(aPos, 0.9999, 1.0);
}
)";

const char* kSkyFragmentShaderSrc = R"(#version 300 es
precision highp float;

in vec2 vNdc;

uniform mat4 uInvViewProj;
uniform vec3 uCameraPos;

// Sky Atmosphere
uniform vec3 uZenithColor;
uniform vec3 uHorizonColor;
uniform float uRayleighScatter;
uniform float uMieScatter;
uniform float uSunDiscSize;
uniform float uSunGlowIntensity;

// Sun (DirectionalLight)
uniform int uHasDirLight;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform float uSunIntensity;

// Volumetric Clouds
uniform int uCloudsEnabled;
uniform float uCloudCoverage;
uniform float uCloudDensity;
uniform float uCloudAltitude;
uniform float uCloudScale;
uniform float uCloudWindSpeed;
uniform float uTimeSec;

// Fog Horizon Blend
uniform int uFogEnabled;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uFogFalloff;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbmClouds(vec2 p) {
    float val = 0.0;
    float amp = 0.52;
    mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
    for (int i = 0; i < 4; ++i) {
        val += amp * valueNoise(p);
        p = rot * p * 2.05 + vec2(13.7, 7.3);
        amp *= 0.50;
    }
    return val;
}

void main() {
    vec4 worldFar = uInvViewProj * vec4(vNdc, 1.0, 1.0);
    vec3 worldPos = worldFar.xyz / max(abs(worldFar.w), 0.0001);
    vec3 rayDir = normalize(worldPos - uCameraPos);

    float elev = clamp(rayDir.y, 0.0, 1.0);
    float scatterPow = mix(0.66, 0.36, clamp(uRayleighScatter * 0.5, 0.0, 1.0));
    vec3 skyCol = mix(uHorizonColor, uZenithColor, pow(elev, scatterPow));

    // Rayleigh horizon brightening band
    float horizonGlow = exp(-elev * 10.0) * 0.14 * clamp(uRayleighScatter, 0.0, 2.0);
    skyCol += mix(uHorizonColor, vec3(0.85, 0.92, 1.0), 0.55) * horizonGlow;

    if (rayDir.y < 0.0) {
        skyCol = mix(uHorizonColor, uHorizonColor * 0.68, clamp(-rayDir.y * 3.0, 0.0, 1.0));
    }

    // Sun Disc & Atmospheric Mie Scattering Halo
    float sunCos = 0.0;
    if (uHasDirLight != 0) {
        vec3 sunDir = normalize(uSunDir);
        sunCos = max(dot(rayDir, sunDir), 0.0);
        float energy = clamp(uSunIntensity * 0.34, 0.15, 2.2);
        float mieWide = pow(sunCos, 6.0) * 0.22 * uMieScatter;
        float mieTight = pow(sunCos, 48.0) * 0.48 * uSunGlowIntensity;
        float discEdge = 1.0 - 0.00048 * max(uSunDiscSize, 0.2);
        float sunDisc = smoothstep(discEdge - 0.00028, discEdge, sunCos) * 2.1 * uSunGlowIntensity;
        skyCol += uSunColor * energy * (mieWide + mieTight + sunDisc);
    }

    // Volumetric-style 3D layered cumulus clouds sweeping across sky
    if (uCloudsEnabled != 0 && rayDir.y > 0.012) {
        float alt = max(uCloudAltitude, 0.35) * 145.0;
        float t = alt / (rayDir.y + 0.092);
        vec2 hitXZ = uCameraPos.xz + rayDir.xz * t;

        // Slight diagonal bank alignment matching sunlit cumulus sweep
        float ca = 0.87;
        float sa = 0.49;
        vec2 rotXZ = vec2(hitXZ.x * ca - hitXZ.y * sa, hitXZ.x * sa + hitXZ.y * ca);
        vec2 wind = vec2(uTimeSec * uCloudWindSpeed * 18.0, uTimeSec * uCloudWindSpeed * 6.5);
        vec2 cloudUv = rotXZ * (0.0032 * max(uCloudScale, 0.25)) + wind;

        float baseFbm = fbmClouds(cloudUv);
        float detailFbm = fbmClouds(cloudUv * 2.35 + vec2(4.2, -2.9));
        float shape = baseFbm * 0.78 + detailFbm * 0.22;

        // Subtle macro diagonal sweep bias (clear blue upper-left, denser cumulus mid/right sweep)
        float diagBias = clamp((rayDir.x * 0.45 + 0.55) * 0.14 - pow(max(rayDir.y - 0.35, 0.0), 1.4) * 0.22, -0.18, 0.16);
        float threshold = clamp(1.0 - uCloudCoverage - diagBias, 0.10, 0.90);
        float cloudAlpha = smoothstep(threshold, threshold + 0.24, shape);
        cloudAlpha *= clamp(uCloudDensity, 0.0, 1.5);

        // Directional self-shadowing along sun vector for 3D puff volume
        vec2 sunStep = normalize(vec2(uSunDir.x + 0.001, uSunDir.z + 0.001)) * 0.28;
        float shadowSample = fbmClouds(cloudUv + sunStep);
        float lit = clamp((baseFbm - shadowSample) * 2.4 + 0.62, 0.0, 1.0);
        lit = mix(lit, 1.0, smoothstep(0.08, 0.45, rayDir.y) * 0.25);

        vec3 shadowCol = mix(uHorizonColor * 0.82, vec3(0.46, 0.58, 0.75), 0.55);
        vec3 litCol = vec3(0.96, 0.97, 0.99) + (uHasDirLight != 0 ? uSunColor * 0.12 : vec3(0.0));
        vec3 cloudCol = mix(shadowCol, litCol, lit);

        // Forward silver-lining rim glow around sunlit fringes
        if (uHasDirLight != 0) {
            float silverLining = pow(sunCos, 8.0) * (1.0 - cloudAlpha * 0.65) * 0.35;
            cloudCol += uSunColor * silverLining;
        }

        // Fade smoothly into distant horizon mist
        float horizonFade = smoothstep(0.014, 0.17, rayDir.y);
        skyCol = mix(skyCol, cloudCol, clamp(cloudAlpha * horizonFade, 0.0, 0.96));
    }

    // Horizon atmospheric veil matching ExponentialHeightFog seamlessly
    if (uFogEnabled != 0) {
        float fogBand = exp(-max(rayDir.y, 0.0) * mix(22.0, 7.0, clamp(uFogFalloff, 0.0, 1.0))) *
                        clamp(uFogDensity * 180.0, 0.0, 0.75);
        vec3 horizonAtmos = mix(uHorizonColor, uFogColor, 0.45);
        skyCol = mix(skyCol, horizonAtmos, fogBand);
    }

    fragColor = vec4(clamp(skyCol, 0.0, 1.0), 1.0);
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
    if (!HasCurrentEglContext()) {
        ASTA_LOGE("Renderer::Initialize skipped: no current EGL context on calling thread.");
        return false;
    }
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

    if (!BuildBuiltinMeshes() || !BuildSkyQuad()) {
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
    m_waterMesh.Destroy();
    m_cylinderMesh.Destroy();
    m_coneMesh.Destroy();
    m_capsuleMesh.Destroy();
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
    m_envMarkersMesh.Destroy();
    m_physicsDebugMesh.Destroy();
    DestroySkyQuad();

    m_shadowMap.Destroy();
    m_textures.ShutdownGpu();
    m_assetManager.Clear();
    m_gpuMemTracker.Reset();

    m_pbrShader.Destroy();
    m_skyShader.Destroy();
    m_shadowShader.Destroy();
    m_lineShader.Destroy();
    m_waterShader.Destroy();
    m_initialized = false;
}

void Renderer::OnResize(i32 width, i32 height) {
    m_viewportWidth = (width > 0) ? width : 1;
    m_viewportHeight = (height > 0) ? height : 1;
    if (m_initialized && HasCurrentEglContext()) {
        glViewport(0, 0, m_viewportWidth, m_viewportHeight);
    }
}

bool Renderer::RecompileShaders() {
    if (!m_initialized || !HasCurrentEglContext()) {
        ASTA_LOGW("Renderer::RecompileShaders skipped (initialized=%d, hasEgl=%d).",
                  m_initialized ? 1 : 0, HasCurrentEglContext() ? 1 : 0);
        return false;
    }
    return BuildShaders();
}

void Renderer::SetShadowQuality(ShadowQuality quality) {
    m_shadowQuality = quality;
    if (m_initialized && HasCurrentEglContext()) {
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

    if (!m_initialized || !HasCurrentEglContext()) {
        ASTA_LOGW("RegisterCustomObjMesh skipped: no current EGL context.");
        return 0;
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

    if (!m_initialized || !HasCurrentEglContext()) {
        ASTA_LOGW("RegisterCustomSkeletalMesh skipped: no current EGL context.");
        return 0;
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
    if (!m_initialized || !HasCurrentEglContext()) return 0;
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

static const char* kWaterVertexShaderSrc = R"(#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
uniform mat4 uViewProj;
uniform float uWaterLevel;
uniform float uWaterExtent;
uniform float uTimeSec;
uniform float uWaveHeight;
uniform float uWaveSpeed;
out vec3 vWorldPos;
void main() {
    vec3 wp = vec3(aPos.x * uWaterExtent, uWaterLevel, aPos.z * uWaterExtent);
    float t = uTimeSec * uWaveSpeed;
    float w1 = sin(wp.x * 0.55 + t * 1.4) * cos(wp.z * 0.42 - t * 0.9);
    float w2 = sin((wp.x - wp.z) * 0.85 + t * 1.9) * 0.5;
    wp.y += (w1 + w2) * uWaveHeight;
    vWorldPos = wp;
    gl_Position = uViewProj * vec4(wp, 1.0);
}
)";

static const char* kWaterFragmentShaderSrc = R"(#version 300 es
precision highp float;
in vec3 vWorldPos;
uniform vec3 uCameraPos;
uniform float uTimeSec;
uniform float uWaveSpeed;
uniform vec3 uShallowColor;
uniform vec3 uDeepColor;
uniform vec3 uSkyHorizon;
uniform vec3 uDirLightDir;
uniform vec3 uDirLightColor;
uniform float uOpacity;
uniform float uReflectionStrength;
out vec4 fragColor;
void main() {
    float t = uTimeSec * uWaveSpeed;
    vec2 p = vWorldPos.xz;
    float nx = cos(p.x * 0.55 + t * 1.4) * 0.12 + cos((p.x - p.y) * 0.85 + t * 1.9) * 0.08;
    float nz = -sin(p.y * 0.42 - t * 0.9) * 0.11 - cos((p.x - p.y) * 0.85 + t * 1.9) * 0.08;
    vec3 N = normalize(vec3(-nx, 1.0, -nz));
    vec3 V = normalize(uCameraPos - vWorldPos);
    float ndv = clamp(dot(N, V), 0.001, 1.0);
    float fresnel = pow(1.0 - ndv, 3.2);
    float distFactor = clamp(length(uCameraPos.xz - p) / 42.0, 0.0, 1.0);
    vec3 waterCol = mix(uShallowColor, uDeepColor, clamp(distFactor + (1.0 - ndv) * 0.35, 0.0, 1.0));
    waterCol = mix(waterCol, uSkyHorizon, fresnel * uReflectionStrength);
    vec3 L = normalize(-uDirLightDir);
    vec3 H = normalize(V + L);
    float spec = pow(max(dot(N, H), 0.0), 96.0);
    waterCol += uDirLightColor * spec * 1.15;
    float alpha = clamp(mix(uOpacity * 0.72, uOpacity, fresnel), 0.25, 0.96);
    fragColor = vec4(waterCol, alpha);
}
)";

bool Renderer::BuildShaders() {
    const bool pbrOk = m_pbrShader.CompileFromSource(
        kPbrVertexShaderSrc, kPbrFragmentShaderSrc, "ASTA_PBRStandard");
    const bool skyOk = m_skyShader.CompileFromSource(
        kSkyVertexShaderSrc, kSkyFragmentShaderSrc, "ASTA_SkyAtmosphere");
    const bool shadowOk = m_shadowShader.CompileFromSource(
        kShadowVertexShaderSrc, kShadowFragmentShaderSrc, "ASTA_ShadowDepth");
    const bool lineOk = m_lineShader.CompileFromSource(
        kLineVertexShaderSrc, kLineFragmentShaderSrc, "ASTA_DebugLine");
    const bool waterOk = m_waterShader.CompileFromSource(
        kWaterVertexShaderSrc, kWaterFragmentShaderSrc, "ASTA_WaterPlane");
    return pbrOk && skyOk && shadowOk && lineOk && waterOk;
}

bool Renderer::BuildSkyQuad() {
    DestroySkyQuad();
    const f32 quadVerts[12] = {
        -1.0f, -1.0f,
         1.0f, -1.0f,
         1.0f,  1.0f,
        -1.0f, -1.0f,
         1.0f,  1.0f,
        -1.0f,  1.0f
    };
    glGenVertexArrays(1, &m_skyQuadVao);
    glGenBuffers(1, &m_skyQuadVbo);
    glBindVertexArray(m_skyQuadVao);
    glBindBuffer(GL_ARRAY_BUFFER, m_skyQuadVbo);
    glBufferData(GL_ARRAY_BUFFER, sizeof(quadVerts), quadVerts, GL_STATIC_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 2 * sizeof(f32), nullptr);
    glBindVertexArray(0);
    return m_skyQuadVao != 0;
}

void Renderer::DestroySkyQuad() {
    const bool hasCtx = HasCurrentEglContext();
    if (m_skyQuadVbo != 0) {
        if (hasCtx) {
            glDeleteBuffers(1, &m_skyQuadVbo);
        }
        m_skyQuadVbo = 0;
    }
    if (m_skyQuadVao != 0) {
        if (hasCtx) {
            glDeleteVertexArrays(1, &m_skyQuadVao);
        }
        m_skyQuadVao = 0;
    }
}

bool Renderer::BuildBuiltinMeshes() {
    m_cubeMesh = Mesh::CreateCube(1.4f);
    m_sphereMesh = Mesh::CreateSphere(0.78f, 24, 16);
    m_planeMesh = Mesh::CreatePlane(14.0f, 1);
    m_waterMesh = Mesh::CreatePlane(2.0f, 44);
    m_cylinderMesh = Mesh::CreateCylinder(0.6f, 1.5f, 24);
    m_coneMesh = Mesh::CreateCone(0.68f, 1.6f, 24);
    m_capsuleMesh = Mesh::CreateCapsule(0.55f, 1.0f, 24, 8);
    m_skinnedHumanoidMesh = Mesh::CreateSkinnedHumanoid();

    m_gpuMemTracker.AddMeshBuffer(
        m_cubeMesh.GetStaticGpuBytes() + m_sphereMesh.GetStaticGpuBytes() +
        m_planeMesh.GetStaticGpuBytes() + m_waterMesh.GetStaticGpuBytes() +
        m_cylinderMesh.GetStaticGpuBytes() +
        m_coneMesh.GetStaticGpuBytes() + m_capsuleMesh.GetStaticGpuBytes() +
        m_skinnedHumanoidMesh.GetStaticGpuBytes(),
        32u
    );

    m_gridMesh = LineMesh::CreateGrid(36, 1.0f);
    m_axesMesh = LineMesh::CreateAxes(2.4f);
    m_gizmoTranslate = LineMesh::CreateGizmoTranslate(1.45f);
    m_gizmoRotate = LineMesh::CreateGizmoRotate(1.18f, 36);
    m_gizmoScale = LineMesh::CreateGizmoScale(1.35f);
    m_lightDiamond = LineMesh::CreateLightDiamond(0.28f);

    return m_cubeMesh.IsValid() && m_sphereMesh.IsValid() && m_planeMesh.IsValid() &&
           m_waterMesh.IsValid() && m_cylinderMesh.IsValid() && m_coneMesh.IsValid() &&
           m_capsuleMesh.IsValid() && m_skinnedHumanoidMesh.IsValid();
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
        case EntityType::Capsule:  return &m_capsuleMesh;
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
    const AnimationSystem* animationSystem,
    f32 deltaTimeSec,
    GizmoAxisLock axisLock,
    const FoliageSystem* foliage,
    const WaterSettings* water,
    f32 exposureEV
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

    if (!m_initialized || !HasCurrentEglContext()) return;

    m_skyTimeSec += Clamp(deltaTimeSec, 0.0f, 0.1f);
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

    // Gather active lights, environment actors & cull/bucket mesh entities in a single pass
    const Entity* dirLight = nullptr;
    std::array<const Entity*, 4> pointLights{};
    size_t pointLightCount = 0;
    std::array<const Entity*, 2> spotLights{};
    size_t spotLightCount = 0;

    bool foundSky = false, skyVisible = false;
    bool foundClouds = false, cloudsVisible = false;
    bool foundFog = false, fogVisible = false;
    bool foundSkyLight = false, skyLightVisible = false;
    Vec3 skyLightColor = scene.GetAmbientColor();
    f32 skyLightIntensity = scene.GetAmbientIntensity();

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
        const bool isVis = scene.IsEffectivelyVisible(e.id);
        if (e.type == EntityType::SkyAtmosphere) {
            foundSky = true;
            if (isVis) skyVisible = true;
        } else if (e.type == EntityType::VolumetricCloud) {
            foundClouds = true;
            if (isVis) cloudsVisible = true;
        } else if (e.type == EntityType::ExponentialHeightFog) {
            foundFog = true;
            if (isVis) fogVisible = true;
        } else if (e.type == EntityType::SkyLight) {
            foundSkyLight = true;
            if (isVis) {
                skyLightVisible = true;
                skyLightColor = e.light.color;
                skyLightIntensity = e.light.intensity;
            }
        }

        if (!isVis) continue;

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

    const bool fallbackEnv = scene.AllowFallbackEnvironment();
    const bool skyActive = (foundSky ? skyVisible : fallbackEnv) && (m_renderMode != RenderMode::Wireframe);
    const bool cloudsActive = (foundClouds ? cloudsVisible : fallbackEnv) && skyActive;
    const bool fogActive = (foundFog ? fogVisible : fallbackEnv) && (m_renderMode != RenderMode::Wireframe);

    const Vec3 effectiveAmbientColor = (foundSkyLight && skyLightVisible)
        ? skyLightColor
        : scene.GetAmbientColor();
    const f32 effectiveAmbientIntensity = (scene.GetAmbientIntensity() <= 0.001f)
        ? 0.0f
        : ((foundSkyLight && !skyLightVisible)
            ? 0.0f
            : (foundSkyLight ? skyLightIntensity : scene.GetAmbientIntensity()));

    const bool shadowsActive = (dirLight != nullptr && dirLight->light.castShadows && m_shadowMap.IsValid() &&
                                m_renderMode != RenderMode::Unlit && m_renderMode != RenderMode::Wireframe);

    // ================= PASS 1: REAL-TIME SHADOW DEPTH MAP =================
    Vec3 dirLightDir{-0.22f, -0.44f, 0.87f};
    if (dirLight) {
        dirLightDir = ComputeLightDirection(*dirLight);
    }

    if (shadowsActive && m_shadowShader.IsValid()) {
        const Vec3 lightPos = -dirLightDir * 16.0f;
        const Mat4 lightView = Mat4::LookAt(lightPos, {0.0f, 0.0f, 0.0f}, {0.0f, 1.0f, 0.0f});
        const Mat4 lightProj = Mat4::Ortho(-11.0f, 11.0f, -11.0f, 11.0f, 1.0f, 40.0f);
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

    // ================= PASS 0 & PASS 2: SKY ATMOSPHERE + MAIN FORWARD PBR PASS =================
    glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

    if (skyActive && m_skyShader.IsValid() && m_skyQuadVao != 0) {
        Mat4 invViewProj = Mat4::Identity();
        viewProj.Inverse(invViewProj);
        const auto& skyCfg = scene.GetSkyAtmosphereSettings();
        const auto& cloudCfg = scene.GetVolumetricCloudSettings();
        const auto& fogCfg = scene.GetHeightFogSettings();

        glDisable(GL_DEPTH_TEST);
        glDepthMask(GL_FALSE);
        m_skyShader.Bind();
        m_skyShader.SetMat4("uInvViewProj", invViewProj);
        m_skyShader.SetVec3("uCameraPos", cameraPos);
        m_skyShader.SetVec3("uZenithColor", {skyCfg.zenithR, skyCfg.zenithG, skyCfg.zenithB});
        m_skyShader.SetVec3("uHorizonColor", {skyCfg.horizonR, skyCfg.horizonG, skyCfg.horizonB});
        m_skyShader.SetFloat("uRayleighScatter", skyCfg.rayleighScatter);
        m_skyShader.SetFloat("uMieScatter", skyCfg.mieScatter);
        m_skyShader.SetFloat("uSunDiscSize", skyCfg.sunDiscSize);
        m_skyShader.SetFloat("uSunGlowIntensity", skyCfg.sunGlowIntensity);

        m_skyShader.SetInt("uHasDirLight", dirLight ? 1 : 0);
        if (dirLight) {
            m_skyShader.SetVec3("uSunDir", (-dirLightDir).Normalized());
            m_skyShader.SetVec3("uSunColor", dirLight->light.color);
            m_skyShader.SetFloat("uSunIntensity", dirLight->light.intensity);
        } else {
            m_skyShader.SetVec3("uSunDir", Vec3{0.22f, 0.44f, -0.87f}.Normalized());
            m_skyShader.SetVec3("uSunColor", Vec3{1.0f, 0.97f, 0.92f});
            m_skyShader.SetFloat("uSunIntensity", 0.0f);
        }

        m_skyShader.SetInt("uCloudsEnabled", cloudsActive ? 1 : 0);
        m_skyShader.SetFloat("uCloudCoverage", cloudCfg.coverage);
        m_skyShader.SetFloat("uCloudDensity", cloudCfg.density);
        m_skyShader.SetFloat("uCloudAltitude", cloudCfg.altitude);
        m_skyShader.SetFloat("uCloudScale", cloudCfg.cloudScale);
        m_skyShader.SetFloat("uCloudWindSpeed", cloudCfg.windSpeed);
        m_skyShader.SetFloat("uTimeSec", m_skyTimeSec);

        m_skyShader.SetInt("uFogEnabled", fogActive ? 1 : 0);
        m_skyShader.SetVec3("uFogColor", {fogCfg.colorR, fogCfg.colorG, fogCfg.colorB});
        m_skyShader.SetFloat("uFogDensity", fogCfg.density);
        m_skyShader.SetFloat("uFogFalloff", fogCfg.horizonFalloff);

        glBindVertexArray(m_skyQuadVao);
        glDrawArrays(GL_TRIANGLES, 0, 6);
        glBindVertexArray(0);
        Shader::Unbind();
        glDepthMask(GL_TRUE);
        glEnable(GL_DEPTH_TEST);
        ++outStats.drawCalls;
        outStats.triangleCount += 2;
    }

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
        m_pbrShader.SetFloat("uAlphaCutoff", mat->alphaCutoff);
        if (mat->doubleSided) glDisable(GL_CULL_FACE); else glEnable(GL_CULL_FACE);

        const Texture* albedoTex = m_textures.GetTexture(mat->albedoTextureId);
        if (albedoTex) {
            albedoTex->Bind(0);
            m_pbrShader.SetInt("uAlbedoMap", 0);
            m_pbrShader.SetInt("uUseAlbedoMap", 1);
            m_pbrShader.SetInt("uUseWorldChecker", 0);
        } else if (mat->useCheckerPattern) {
            m_textures.GetChecker().Bind(0);
            m_pbrShader.SetInt("uAlbedoMap", 0);
            m_pbrShader.SetInt("uUseAlbedoMap", 0);
            m_pbrShader.SetInt("uUseWorldChecker", 1);
        } else {
            m_textures.GetDefaultWhite().Bind(0);
            m_pbrShader.SetInt("uAlbedoMap", 0);
            m_pbrShader.SetInt("uUseAlbedoMap", 0);
            m_pbrShader.SetInt("uUseWorldChecker", 0);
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

        const Texture* mrTex = m_textures.GetTexture(mat->metallicRoughnessTextureId);
        if (mrTex) {
            mrTex->Bind(3);
            m_pbrShader.SetInt("uMetallicRoughnessMap", 3);
            m_pbrShader.SetInt("uUseMetallicRoughnessMap", 1);
        } else {
            m_textures.GetDefaultWhite().Bind(3);
            m_pbrShader.SetInt("uMetallicRoughnessMap", 3);
            m_pbrShader.SetInt("uUseMetallicRoughnessMap", 0);
        }

        const Texture* occTex = m_textures.GetTexture(mat->occlusionTextureId);
        if (occTex) {
            occTex->Bind(4);
            m_pbrShader.SetInt("uOcclusionMap", 4);
            m_pbrShader.SetInt("uUseOcclusionMap", 1);
        } else {
            m_textures.GetDefaultWhite().Bind(4);
            m_pbrShader.SetInt("uOcclusionMap", 4);
            m_pbrShader.SetInt("uUseOcclusionMap", 0);
        }

        const Texture* emTex = m_textures.GetTexture(mat->emissiveTextureId);
        if (emTex) {
            emTex->Bind(5);
            m_pbrShader.SetInt("uEmissiveMap", 5);
            m_pbrShader.SetInt("uUseEmissiveMap", 1);
        } else {
            m_textures.GetDefaultWhite().Bind(5);
            m_pbrShader.SetInt("uEmissiveMap", 5);
            m_pbrShader.SetInt("uUseEmissiveMap", 0);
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
        const i32 pbrShadingMode = (m_renderMode == RenderMode::Unlit) ? 1
            : (m_renderMode == RenderMode::DetailLighting) ? 2
            : (m_renderMode == RenderMode::MaterialPreview) ? 3 : 0;
        m_pbrShader.SetInt("uShadingMode", pbrShadingMode);
        m_pbrShader.SetFloat("uExposureEV", exposureEV);

        const f32 effectivePreviewAmbient = (m_renderMode == RenderMode::MaterialPreview)
            ? std::max(effectiveAmbientIntensity, 0.72f)
            : effectiveAmbientIntensity;
        m_pbrShader.SetVec3("uAmbientColor", effectiveAmbientColor);
        m_pbrShader.SetFloat("uAmbientIntensity", effectivePreviewAmbient);

        const auto& skyCfg = scene.GetSkyAtmosphereSettings();
        const auto& fogCfg = scene.GetHeightFogSettings();
        m_pbrShader.SetInt("uFogEnabled", fogActive ? 1 : 0);
        m_pbrShader.SetVec3("uFogColor", {fogCfg.colorR, fogCfg.colorG, fogCfg.colorB});
        m_pbrShader.SetVec3("uHorizonColor", {skyCfg.horizonR, skyCfg.horizonG, skyCfg.horizonB});
        m_pbrShader.SetFloat("uFogDensity", fogCfg.density);
        m_pbrShader.SetFloat("uFogStartDist", fogCfg.startDistance);
        m_pbrShader.SetFloat("uFogFalloff", fogCfg.horizonFalloff);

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
            glEnable(GL_CULL_FACE);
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

        // ASTA 1.0 Foliage Pass (real GPU meshes snapped to terrain)
        if (foliage != nullptr && foliage->GetInstanceCount() > 0 && m_coneMesh.IsValid() && m_cylinderMesh.IsValid()) {
            m_pbrShader.SetInt("uUseInstancing", 0);
            m_pbrShader.SetInt("uUseSkinning", 0);
            m_pbrShader.SetInt("uUseAlbedoMap", 0);
            m_pbrShader.SetInt("uUseNormalMap", 0);
            m_pbrShader.SetInt("uUseWorldChecker", 0);
            m_pbrShader.SetInt("uReceiveShadows", 1);
            m_pbrShader.SetInt("uIsSelected", 0);
            m_pbrShader.SetFloat("uAlpha", 1.0f);
            m_pbrShader.SetFloat("uMetallic", 0.0f);
            m_pbrShader.SetVec3("uEmissive", {0.0f, 0.0f, 0.0f});
            for (const FoliageInstance& fi : foliage->GetInstances()) {
                const Mat4 base = Mat4::Translate(fi.position) * Mat4::RotateY(fi.yawDeg);
                if (fi.type == FoliageType::Tree) {
                    // Trunk
                    m_pbrShader.SetVec3("uBaseColor", {0.36f, 0.24f, 0.14f});
                    m_pbrShader.SetFloat("uRoughness", 0.88f);
                    const Mat4 trunk = base * Mat4::Translate({0.0f, 0.55f * fi.scale, 0.0f}) * Mat4::Scale({0.16f * fi.scale, 1.1f * fi.scale, 0.16f * fi.scale});
                    m_pbrShader.SetMat4("uModel", trunk);
                    m_cylinderMesh.DrawTriangles();
                    // Canopy
                    m_pbrShader.SetVec3("uBaseColor", {0.16f, 0.44f, 0.18f});
                    m_pbrShader.SetFloat("uRoughness", 0.78f);
                    const Mat4 crown = base * Mat4::Translate({0.0f, 1.55f * fi.scale, 0.0f}) * Mat4::Scale({0.78f * fi.scale, 1.35f * fi.scale, 0.78f * fi.scale});
                    m_pbrShader.SetMat4("uModel", crown);
                    m_coneMesh.DrawTriangles();
                    outStats.drawCalls += 2;
                    outStats.triangleCount += m_cylinderMesh.GetTriangleCount() + m_coneMesh.GetTriangleCount();
                } else if (fi.type == FoliageType::Rock) {
                    m_pbrShader.SetVec3("uBaseColor", {0.46f, 0.46f, 0.48f});
                    m_pbrShader.SetFloat("uRoughness", 0.85f);
                    const Mat4 rock = base * Mat4::Translate({0.0f, 0.18f * fi.scale, 0.0f}) * Mat4::Scale({0.42f * fi.scale, 0.28f * fi.scale, 0.36f * fi.scale});
                    m_pbrShader.SetMat4("uModel", rock);
                    m_sphereMesh.DrawTriangles();
                    ++outStats.drawCalls;
                    outStats.triangleCount += m_sphereMesh.GetTriangleCount();
                } else if (fi.type == FoliageType::Bush) {
                    m_pbrShader.SetVec3("uBaseColor", {0.20f, 0.50f, 0.20f});
                    m_pbrShader.SetFloat("uRoughness", 0.80f);
                    const Mat4 bush = base * Mat4::Translate({0.0f, 0.24f * fi.scale, 0.0f}) * Mat4::Scale({0.48f * fi.scale, 0.34f * fi.scale, 0.48f * fi.scale});
                    m_pbrShader.SetMat4("uModel", bush);
                    m_sphereMesh.DrawTriangles();
                    ++outStats.drawCalls;
                    outStats.triangleCount += m_sphereMesh.GetTriangleCount();
                } else {
                    // Grass tuft
                    m_pbrShader.SetVec3("uBaseColor", {0.28f, 0.62f, 0.22f});
                    m_pbrShader.SetFloat("uRoughness", 0.72f);
                    const Mat4 blade = base * Mat4::Translate({0.0f, 0.18f * fi.scale, 0.0f}) * Mat4::Scale({0.14f * fi.scale, 0.38f * fi.scale, 0.14f * fi.scale});
                    m_pbrShader.SetMat4("uModel", blade);
                    m_coneMesh.DrawTriangles();
                    ++outStats.drawCalls;
                    outStats.triangleCount += m_coneMesh.GetTriangleCount();
                }
            }
            outStats.foliageInstanceCount = foliage->GetInstanceCount();
        }

        Shader::Unbind();
        if (drawWire) {
            glDisable(GL_POLYGON_OFFSET_FILL);
        }
    }

    // ASTA 1.0 Animated GLSL ES 3.0 Water Plane Pass
    if (water != nullptr && water->enabled && m_waterShader.IsValid() && m_waterMesh.IsValid() && m_renderMode != RenderMode::Wireframe) {
        outStats.waterEnabled = 1u;
        const auto& skyCfg = scene.GetSkyAtmosphereSettings();
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glDepthMask(GL_FALSE);
        glDisable(GL_CULL_FACE);
        m_waterShader.Bind();
        m_waterShader.SetMat4("uViewProj", viewProj);
        m_waterShader.SetFloat("uWaterLevel", water->levelY);
        m_waterShader.SetFloat("uWaterExtent", water->extent);
        m_waterShader.SetFloat("uTimeSec", m_skyTimeSec);
        m_waterShader.SetFloat("uWaveHeight", water->waveHeight);
        m_waterShader.SetFloat("uWaveSpeed", water->waveSpeed);
        m_waterShader.SetVec3("uCameraPos", cameraPos);
        m_waterShader.SetVec3("uShallowColor", {water->shallowR, water->shallowG, water->shallowB});
        m_waterShader.SetVec3("uDeepColor", {water->deepR, water->deepG, water->deepB});
        m_waterShader.SetVec3("uSkyHorizon", {skyCfg.horizonR, skyCfg.horizonG, skyCfg.horizonB});
        m_waterShader.SetVec3("uDirLightDir", dirLight ? dirLightDir : Vec3{-0.45f, -0.78f, -0.42f}.Normalized());
        m_waterShader.SetVec3("uDirLightColor", dirLight ? dirLight->light.color : Vec3{1.0f, 0.96f, 0.88f});
        m_waterShader.SetFloat("uOpacity", water->opacity);
        m_waterShader.SetFloat("uReflectionStrength", water->reflectionStrength);
        m_waterMesh.DrawTriangles();
        ++outStats.drawCalls;
        outStats.triangleCount += m_waterMesh.GetTriangleCount();
        Shader::Unbind();
        glEnable(GL_CULL_FACE);
        glDepthMask(GL_TRUE);
        glDisable(GL_BLEND);
    }
    outStats.exposureEV = exposureEV;

    // ================= PASS 3: GRID, AXES, WIREFRAME, LIGHT MARKERS & GIZMOS =================
    if (m_lineShader.IsValid()) {
        m_lineShader.Bind();
        m_lineShader.SetMat4("uViewProj", viewProj);

        const Mat4 identity = Mat4::Identity();
        m_lineShader.SetMat4("uModel", identity);
        m_lineShader.SetInt("uUseOverrideColor", 0);

        if (m_showGrid && m_gridMesh.IsValid() && !isPlaying) {
            m_lineShader.SetInt("uEnableDistanceFade", 1);
            m_lineShader.SetFloat("uFadeStart", 14.0f);
            m_lineShader.SetFloat("uFadeEnd", 36.0f);
            if (skyActive) {
                m_lineShader.SetInt("uUseOverrideColor", 1);
                m_lineShader.SetVec4("uOverrideColor", {0.42f, 0.46f, 0.52f, 0.14f});
            }
            m_gridMesh.Draw();
            m_lineShader.SetInt("uUseOverrideColor", 0);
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

        // Light & UE5 Environment Actor viewport icons in Editor mode
        if (!isPlaying) {
            m_envMarkerVertsScratch.clear();
            auto pushSeg = [&](const Vec3& a, const Vec3& b, const Vec4& col) {
                m_envMarkerVertsScratch.push_back({a, col});
                m_envMarkerVertsScratch.push_back({b, col});
            };
            auto pushCircleXY = [&](const Vec3& c, f32 r, i32 segs, const Vec4& col, f32 startAngle = 0.0f, f32 arcSpan = 6.2831853f) {
                for (i32 s = 0; s < segs; ++s) {
                    const f32 a0 = startAngle + arcSpan * (static_cast<f32>(s) / static_cast<f32>(segs));
                    const f32 a1 = startAngle + arcSpan * (static_cast<f32>(s + 1) / static_cast<f32>(segs));
                    pushSeg(
                        {c.x + std::cos(a0) * r, c.y + std::sin(a0) * r, c.z},
                        {c.x + std::cos(a1) * r, c.y + std::sin(a1) * r, c.z},
                        col
                    );
                }
            };

            m_lineShader.SetInt("uEnableDistanceFade", 0);
            m_lineShader.SetInt("uUseOverrideColor", 1);
            for (const Entity& e : scene.GetEntities()) {
                if (!scene.IsEffectivelyVisible(e.id)) continue;
                const Vec3 p = scene.GetWorldMatrix(e.id).GetTranslation();
                const bool isSel = scene.IsSelected(e.id);
                const Vec4 selAmber{1.0f, 0.78f, 0.22f, 1.0f};

                if (e.type == EntityType::DirectionalLight) {
                    const Vec4 col = isSel ? selAmber : Vec4{0.96f, 0.96f, 0.92f, 0.95f};
                    pushCircleXY(p, 0.14f, 12, col);
                    for (i32 k = 0; k < 8; ++k) {
                        const f32 ang = static_cast<f32>(k) * (6.2831853f / 8.0f);
                        pushSeg(
                            {p.x + std::cos(ang) * 0.19f, p.y + std::sin(ang) * 0.19f, p.z},
                            {p.x + std::cos(ang) * 0.29f, p.y + std::sin(ang) * 0.29f, p.z},
                            col
                        );
                    }
                    const Vec3 fwd = ComputeLightDirection(e) * 0.55f;
                    pushSeg(p, p + fwd, {0.98f, 0.86f, 0.45f, 0.95f});
                } else if (e.type == EntityType::SkyLight) {
                    const Vec4 col = isSel ? selAmber : Vec4{0.92f, 0.96f, 1.0f, 0.95f};
                    pushCircleXY(p, 0.22f, 12, col, 0.0f, 3.1415926f);
                    pushSeg({p.x - 0.22f, p.y, p.z}, {p.x + 0.22f, p.y, p.z}, col);
                    pushSeg({p.x - 0.12f, p.y - 0.05f, p.z}, {p.x - 0.14f, p.y - 0.22f, p.z}, col);
                    pushSeg({p.x, p.y - 0.05f, p.z}, {p.x, p.y - 0.25f, p.z}, col);
                    pushSeg({p.x + 0.12f, p.y - 0.05f, p.z}, {p.x + 0.14f, p.y - 0.22f, p.z}, col);
                } else if (e.type == EntityType::VolumetricCloud) {
                    const Vec4 col = isSel ? selAmber : Vec4{0.94f, 0.97f, 1.0f, 0.95f};
                    pushSeg({p.x - 0.22f, p.y - 0.06f, p.z}, {p.x + 0.22f, p.y - 0.06f, p.z}, col);
                    pushCircleXY({p.x - 0.10f, p.y - 0.02f, p.z}, 0.11f, 8, col, 0.2f, 2.9f);
                    pushCircleXY({p.x + 0.04f, p.y + 0.03f, p.z}, 0.13f, 8, col, -0.2f, 3.2f);
                    pushCircleXY({p.x + 0.15f, p.y - 0.01f, p.z}, 0.09f, 6, col, -0.5f, 2.8f);
                } else if (e.type == EntityType::SkyAtmosphere) {
                    const Vec4 col = isSel ? selAmber : Vec4{0.84f, 0.92f, 1.0f, 0.95f};
                    pushCircleXY({p.x, p.y - 0.06f, p.z}, 0.16f, 10, col, 0.0f, 3.1415926f);
                    pushSeg({p.x - 0.24f, p.y - 0.06f, p.z}, {p.x + 0.24f, p.y - 0.06f, p.z}, col);
                    pushSeg({p.x, p.y + 0.14f, p.z}, {p.x, p.y + 0.24f, p.z}, col);
                    pushSeg({p.x - 0.17f, p.y + 0.08f, p.z}, {p.x - 0.24f, p.y + 0.15f, p.z}, col);
                    pushSeg({p.x + 0.17f, p.y + 0.08f, p.z}, {p.x + 0.24f, p.y + 0.15f, p.z}, col);
                } else if (e.type == EntityType::ExponentialHeightFog) {
                    const Vec4 col = isSel ? selAmber : Vec4{0.86f, 0.93f, 1.0f, 0.92f};
                    pushSeg({p.x - 0.22f, p.y + 0.06f, p.z}, {p.x + 0.22f, p.y + 0.06f, p.z}, col);
                    pushSeg({p.x - 0.18f, p.y - 0.02f, p.z}, {p.x + 0.20f, p.y - 0.02f, p.z}, col);
                    pushSeg({p.x - 0.24f, p.y - 0.10f, p.z}, {p.x + 0.16f, p.y - 0.10f, p.z}, col);
                } else if (e.type == EntityType::PlayerStart) {
                    const Vec4 col = isSel ? selAmber : Vec4{0.92f, 0.94f, 0.98f, 0.95f};
                    const Vec3 base{p.x, p.y - 0.25f, p.z};
                    // Vertical flag pole & banner
                    pushSeg(base, {p.x, p.y + 0.26f, p.z}, col);
                    pushSeg({p.x, p.y + 0.26f, p.z}, {p.x + 0.24f, p.y + 0.18f, p.z}, col);
                    pushSeg({p.x + 0.24f, p.y + 0.18f, p.z}, {p.x, p.y + 0.08f, p.z}, col);
                    // Spawn ring pad
                    for (i32 s = 0; s < 12; ++s) {
                        const f32 a0 = 6.2831853f * (static_cast<f32>(s) / 12.0f);
                        const f32 a1 = 6.2831853f * (static_cast<f32>(s + 1) / 12.0f);
                        pushSeg(
                            {base.x + std::cos(a0) * 0.22f, base.y, base.z + std::sin(a0) * 0.22f},
                            {base.x + std::cos(a1) * 0.22f, base.y, base.z + std::sin(a1) * 0.22f},
                            col
                        );
                    }
                } else if (e.hasLightComponent && m_lightDiamond.IsValid()) {
                    const Vec4 markerColor = isSel
                        ? Vec4{1.0f, 0.92f, 0.45f, 1.0f}
                        : Vec4{e.light.color.x, e.light.color.y, e.light.color.z, 0.95f};
                    m_lineShader.SetVec4("uOverrideColor", markerColor);
                    m_lineShader.SetMat4("uModel", Mat4::Translate(p));
                    m_lightDiamond.Draw();
                    ++outStats.drawCalls;
                    outStats.lineCount += m_lightDiamond.GetLineCount();
                }
            }

            if (!m_envMarkerVertsScratch.empty() && m_envMarkersMesh.UpdateDynamic(m_envMarkerVertsScratch)) {
                m_lineShader.SetInt("uUseOverrideColor", 0);
                m_lineShader.SetMat4("uModel", identity);
                m_envMarkersMesh.Draw();
                ++outStats.drawCalls;
                outStats.lineCount += m_envMarkersMesh.GetLineCount();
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

                if (axisLock != GizmoAxisLock::Free) {
                    const Vec4 lockGold{1.0f, 0.86f, 0.20f, 1.0f};
                    Vec3 axisDir{1.0f, 0.0f, 0.0f};
                    if (axisLock == GizmoAxisLock::Y) axisDir = {0.0f, 1.0f, 0.0f};
                    else if (axisLock == GizmoAxisLock::Z) axisDir = {0.0f, 0.0f, 1.0f};
                    const std::vector<LineVertex> lockGuide = {
                        {pos - axisDir * 3.5f, lockGold},
                        {pos + axisDir * 3.5f, lockGold}
                    };
                    if (m_physicsDebugMesh.UpdateDynamic(lockGuide)) {
                        m_lineShader.SetMat4("uModel", identity);
                        m_lineShader.SetInt("uUseOverrideColor", 0);
                        m_physicsDebugMesh.Draw();
                        ++outStats.drawCalls;
                        outStats.lineCount += m_physicsDebugMesh.GetLineCount();
                    }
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
