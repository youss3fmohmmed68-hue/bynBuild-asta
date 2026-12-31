#include "world/TerrainSystem.h"
#include <algorithm>
#include <cmath>

namespace asta {

void TerrainSystem::Initialize(i32 resolution, f32 worldExtent, f32 heightScale) {
    m_resolution = std::max(5, resolution);
    m_worldExtent = std::max(4.0f, worldExtent);
    m_heightScale = heightScale;
    m_heights.resize(static_cast<size_t>(m_resolution * m_resolution));

    const f32 span = m_worldExtent * 2.0f;
    for (i32 rz = 0; rz < m_resolution; ++rz) {
        const f32 tz = static_cast<f32>(rz) / static_cast<f32>(m_resolution - 1);
        const f32 wz = -m_worldExtent + tz * span;
        for (i32 rx = 0; rx < m_resolution; ++rx) {
            const f32 tx = static_cast<f32>(rx) / static_cast<f32>(m_resolution - 1);
            const f32 wx = -m_worldExtent + tx * span;
            m_heights[static_cast<size_t>(rz * m_resolution + rx)] = EvaluateProceduralHeight(wx, wz);
        }
    }
}

f32 TerrainSystem::EvaluateProceduralHeight(f32 x, f32 z) const {
    // Keep central spawn pad near (0,0) flat so showcase & physics actors settle predictably,
    // transitioning smoothly into rolling terrain hills outward.
    const f32 r = std::sqrt(x * x + z * z);
    const f32 padBlend = Clamp((r - 2.2f) / 3.5f, 0.0f, 1.0f);
    const f32 smoothPad = padBlend * padBlend * (3.0f - 2.0f * padBlend);

    const f32 h1 = std::sin(x * 0.36f) * std::cos(z * 0.32f);
    const f32 h2 = 0.45f * std::sin(x * 0.72f + z * 0.48f);
    const f32 bowl = 0.025f * std::min(r * r, 80.0f);
    return m_groundY + smoothPad * ((h1 + h2) * 0.55f * m_heightScale + bowl);
}

f32 TerrainSystem::SampleHeight(f32 x, f32 z) const {
    if (!m_enabled || m_heights.empty()) {
        return m_groundY;
    }

    const f32 span = m_worldExtent * 2.0f;
    const f32 u = Clamp((x + m_worldExtent) / span, 0.0f, 1.0f);
    const f32 v = Clamp((z + m_worldExtent) / span, 0.0f, 1.0f);

    const f32 fx = u * static_cast<f32>(m_resolution - 1);
    const f32 fz = v * static_cast<f32>(m_resolution - 1);
    const i32 x0 = std::min(m_resolution - 2, static_cast<i32>(std::floor(fx)));
    const i32 z0 = std::min(m_resolution - 2, static_cast<i32>(std::floor(fz)));
    const f32 tx = fx - static_cast<f32>(x0);
    const f32 tz = fz - static_cast<f32>(z0);

    const f32 h00 = m_heights[static_cast<size_t>(z0 * m_resolution + x0)];
    const f32 h10 = m_heights[static_cast<size_t>(z0 * m_resolution + (x0 + 1))];
    const f32 h01 = m_heights[static_cast<size_t>((z0 + 1) * m_resolution + x0)];
    const f32 h11 = m_heights[static_cast<size_t>((z0 + 1) * m_resolution + (x0 + 1))];

    const f32 hx0 = h00 + (h10 - h00) * tx;
    const f32 hx1 = h01 + (h11 - h01) * tx;
    return hx0 + (hx1 - hx0) * tz;
}

Vec3 TerrainSystem::SampleNormal(f32 x, f32 z) const {
    if (!m_enabled || m_heights.empty()) {
        return {0.0f, 1.0f, 0.0f};
    }
    constexpr f32 eps = 0.2f;
    const f32 hL = SampleHeight(x - eps, z);
    const f32 hR = SampleHeight(x + eps, z);
    const f32 hD = SampleHeight(x, z - eps);
    const f32 hU = SampleHeight(x, z + eps);
    return Vec3{hL - hR, 2.0f * eps, hD - hU}.Normalized();
}

bool TerrainSystem::IntersectRay(const Ray& ray, f32 maxDistance, PhysicsRaycastHit& outHit) const {
    const Vec3 dir = ray.direction.Normalized();
    if (dir.LengthSq() < 1e-8f) return false;

    if (!m_enabled) {
        if (std::fabs(dir.y) < 1e-6f) return false;
        const f32 t = (m_groundY - ray.origin.y) / dir.y;
        if (t < 0.0f || t > maxDistance) return false;
        const Vec3 p = ray.origin + dir * t;
        if (std::fabs(p.x) > m_worldExtent || std::fabs(p.z) > m_worldExtent) return false;
        outHit.hit = true;
        outHit.entityId = 0;
        outHit.distance = t;
        outHit.position = p;
        outHit.normal = {0.0f, 1.0f, 0.0f};
        outHit.isGround = true;
        return true;
    }

    // Raymarch + binary refinement against terrain heightfield
    constexpr i32 kSteps = 128;
    const f32 stepLen = std::min(maxDistance, 80.0f) / static_cast<f32>(kSteps);
    f32 prevT = 0.0f;
    Vec3 prevP = ray.origin;
    f32 prevDiff = prevP.y - SampleHeight(prevP.x, prevP.z);

    for (i32 i = 1; i <= kSteps; ++i) {
        const f32 t = static_cast<f32>(i) * stepLen;
        if (t > maxDistance) break;
        const Vec3 p = ray.origin + dir * t;
        const f32 diff = p.y - SampleHeight(p.x, p.z);
        if (prevDiff >= 0.0f && diff <= 0.0f) {
            f32 lo = prevT;
            f32 hi = t;
            for (i32 b = 0; b < 8; ++b) {
                const f32 mid = 0.5f * (lo + hi);
                const Vec3 mp = ray.origin + dir * mid;
                if (mp.y - SampleHeight(mp.x, mp.z) >= 0.0f) lo = mid;
                else hi = mid;
            }
            const f32 hitT = 0.5f * (lo + hi);
            const Vec3 hitPos = ray.origin + dir * hitT;
            if (std::fabs(hitPos.x) <= m_worldExtent && std::fabs(hitPos.z) <= m_worldExtent) {
                outHit.hit = true;
                outHit.entityId = 0;
                outHit.distance = hitT;
                outHit.position = hitPos;
                outHit.normal = SampleNormal(hitPos.x, hitPos.z);
                outHit.isGround = true;
                return true;
            }
            return false;
        }
        prevT = t;
        prevDiff = diff;
    }
    return false;
}

bool TerrainSystem::BuildTerrainMesh(Mesh& outMesh) const {
    if (m_heights.empty()) return false;

    const i32 n = m_resolution;
    const f32 span = m_worldExtent * 2.0f;
    std::vector<Vertex> vertices;
    vertices.reserve(static_cast<size_t>(n * n));

    for (i32 rz = 0; rz < n; ++rz) {
        const f32 tz = static_cast<f32>(rz) / static_cast<f32>(n - 1);
        const f32 wz = -m_worldExtent + tz * span;
        for (i32 rx = 0; rx < n; ++rx) {
            const f32 tx = static_cast<f32>(rx) / static_cast<f32>(n - 1);
            const f32 wx = -m_worldExtent + tx * span;
            const f32 wy = SampleHeight(wx, wz);
            const Vec3 normal = SampleNormal(wx, wz);

            // Subtle elevation shading in vertex color so terrain contours read clearly
            const f32 heightFactor = Clamp((wy - m_groundY) * 0.25f + 0.55f, 0.35f, 1.0f);
            const Vec3 tint{0.55f * heightFactor, 0.72f * heightFactor, 0.65f * heightFactor};
            vertices.push_back({{wx, wy, wz}, normal, tint, {tx * 8.0f, tz * 8.0f}});
        }
    }

    std::vector<u16> indices;
    indices.reserve(static_cast<size_t>((n - 1) * (n - 1) * 6));
    for (i32 rz = 0; rz < n - 1; ++rz) {
        for (i32 rx = 0; rx < n - 1; ++rx) {
            const u16 tl = static_cast<u16>(rz * n + rx);
            const u16 tr = static_cast<u16>(tl + 1);
            const u16 bl = static_cast<u16>(tl + n);
            const u16 br = static_cast<u16>(bl + 1);
            indices.push_back(tl);
            indices.push_back(bl);
            indices.push_back(tr);
            indices.push_back(tr);
            indices.push_back(bl);
            indices.push_back(br);
        }
    }

    return outMesh.Upload(vertices, indices);
}

} // namespace asta
