#include "world/TerrainSystem.h"
#include <algorithm>
#include <cmath>
#include <sstream>

namespace asta {

void TerrainSystem::Initialize(i32 resolution, f32 worldExtent, f32 heightScale) {
    m_resolution = std::max(5, resolution);
    m_worldExtent = std::max(4.0f, worldExtent);
    m_heightScale = heightScale;
    const size_t count = static_cast<size_t>(m_resolution * m_resolution);
    m_heights.resize(count);
    m_paintLayers.assign(count, 0u);
    m_undoStack.clear();
    m_redoStack.clear();

    const f32 span = m_worldExtent * 2.0f;
    for (i32 rz = 0; rz < m_resolution; ++rz) {
        const f32 tz = static_cast<f32>(rz) / static_cast<f32>(m_resolution - 1);
        const f32 wz = -m_worldExtent + tz * span;
        for (i32 rx = 0; rx < m_resolution; ++rx) {
            const f32 tx = static_cast<f32>(rx) / static_cast<f32>(m_resolution - 1);
            const f32 wx = -m_worldExtent + tx * span;
            const f32 h = EvaluateProceduralHeight(wx, wz);
            const size_t idx = static_cast<size_t>(rz * m_resolution + rx);
            m_heights[idx] = h;
            if (h > m_groundY + 1.15f) m_paintLayers[idx] = 3u;      // Snow peak
            else if (h > m_groundY + 0.55f) m_paintLayers[idx] = 1u; // Rock
            else if (h < m_groundY - 0.15f) m_paintLayers[idx] = 2u; // Sand/shore
            else m_paintLayers[idx] = 0u;                            // Grass
        }
    }
}

f32 TerrainSystem::EvaluateProceduralHeight(f32 x, f32 z) const {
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

void TerrainSystem::PushUndoSnapshot() {
    if (m_heights.empty()) return;
    if (m_undoStack.size() >= kMaxUndoSnapshots) {
        m_undoStack.erase(m_undoStack.begin());
    }
    m_undoStack.push_back({m_heights, m_paintLayers});
    m_redoStack.clear();
}

void TerrainSystem::ApplySnapshot(const Snapshot& snap) {
    if (snap.heights.size() == m_heights.size()) {
        m_heights = snap.heights;
    }
    if (snap.paintLayers.size() == m_paintLayers.size()) {
        m_paintLayers = snap.paintLayers;
    }
}

bool TerrainSystem::Undo() {
    if (m_undoStack.empty()) return false;
    m_redoStack.push_back({m_heights, m_paintLayers});
    Snapshot snap = std::move(m_undoStack.back());
    m_undoStack.pop_back();
    ApplySnapshot(snap);
    return true;
}

bool TerrainSystem::Redo() {
    if (m_redoStack.empty()) return false;
    m_undoStack.push_back({m_heights, m_paintLayers});
    Snapshot snap = std::move(m_redoStack.back());
    m_redoStack.pop_back();
    ApplySnapshot(snap);
    return true;
}

void TerrainSystem::FlattenAll(f32 heightY) {
    if (m_heights.empty()) return;
    PushUndoSnapshot();
    std::fill(m_heights.begin(), m_heights.end(), heightY);
    std::fill(m_paintLayers.begin(), m_paintLayers.end(), 0u);
}

void TerrainSystem::ResetProcedural() {
    PushUndoSnapshot();
    const f32 span = m_worldExtent * 2.0f;
    for (i32 rz = 0; rz < m_resolution; ++rz) {
        const f32 tz = static_cast<f32>(rz) / static_cast<f32>(m_resolution - 1);
        const f32 wz = -m_worldExtent + tz * span;
        for (i32 rx = 0; rx < m_resolution; ++rx) {
            const f32 tx = static_cast<f32>(rx) / static_cast<f32>(m_resolution - 1);
            const f32 wx = -m_worldExtent + tx * span;
            const size_t idx = static_cast<size_t>(rz * m_resolution + rx);
            const f32 h = EvaluateProceduralHeight(wx, wz);
            m_heights[idx] = h;
            if (h > m_groundY + 1.15f) m_paintLayers[idx] = 3u;
            else if (h > m_groundY + 0.55f) m_paintLayers[idx] = 1u;
            else if (h < m_groundY - 0.15f) m_paintLayers[idx] = 2u;
            else m_paintLayers[idx] = 0u;
        }
    }
}

bool TerrainSystem::ApplyBrush(
    f32 worldX,
    f32 worldZ,
    f32 radius,
    f32 strength,
    TerrainBrushMode mode,
    i32 paintLayer,
    bool pushUndo
) {
    if (m_heights.empty()) return false;
    const f32 r = std::max(0.5f, radius);
    const f32 s = Clamp(strength, 0.02f, 2.5f);
    if (pushUndo) PushUndoSnapshot();

    const f32 span = m_worldExtent * 2.0f;
    const f32 targetFlattenY = SampleHeight(worldX, worldZ);
    const std::vector<f32> prevHeights = m_heights;
    bool modified = false;

    for (i32 rz = 0; rz < m_resolution; ++rz) {
        const f32 tz = static_cast<f32>(rz) / static_cast<f32>(m_resolution - 1);
        const f32 wz = -m_worldExtent + tz * span;
        for (i32 rx = 0; rx < m_resolution; ++rx) {
            const f32 tx = static_cast<f32>(rx) / static_cast<f32>(m_resolution - 1);
            const f32 wx = -m_worldExtent + tx * span;
            const f32 dx = wx - worldX;
            const f32 dz = wz - worldZ;
            const f32 dist = std::sqrt(dx * dx + dz * dz);
            if (dist > r) continue;

            const f32 t = 1.0f - (dist / r);
            const f32 falloff = t * t * (3.0f - 2.0f * t);
            const size_t idx = static_cast<size_t>(rz * m_resolution + rx);
            modified = true;

            switch (mode) {
                case TerrainBrushMode::Raise:
                    m_heights[idx] = Clamp(prevHeights[idx] + 0.45f * s * falloff, -8.0f, 16.0f);
                    break;
                case TerrainBrushMode::Lower:
                    m_heights[idx] = Clamp(prevHeights[idx] - 0.45f * s * falloff, -8.0f, 16.0f);
                    break;
                case TerrainBrushMode::Flatten:
                    m_heights[idx] = prevHeights[idx] + (targetFlattenY - prevHeights[idx]) * Clamp(s * falloff, 0.0f, 1.0f);
                    break;
                case TerrainBrushMode::Smooth: {
                    f32 sum = 0.0f;
                    i32 cnt = 0;
                    for (i32 oz = -1; oz <= 1; ++oz) {
                        for (i32 ox = -1; ox <= 1; ++ox) {
                            const i32 nx = rx + ox;
                            const i32 nz = rz + oz;
                            if (nx >= 0 && nx < m_resolution && nz >= 0 && nz < m_resolution) {
                                sum += prevHeights[static_cast<size_t>(nz * m_resolution + nx)];
                                ++cnt;
                            }
                        }
                    }
                    const f32 avg = (cnt > 0) ? (sum / static_cast<f32>(cnt)) : prevHeights[idx];
                    m_heights[idx] = prevHeights[idx] + (avg - prevHeights[idx]) * Clamp(s * falloff * 0.85f, 0.0f, 1.0f);
                    break;
                }
                case TerrainBrushMode::Noise: {
                    const f32 nVal = std::sin(wx * 1.9f + wz * 1.3f) * std::cos(wx * 1.1f - wz * 2.1f);
                    m_heights[idx] = Clamp(prevHeights[idx] + nVal * 0.35f * s * falloff, -8.0f, 16.0f);
                    break;
                }
                case TerrainBrushMode::Erosion: {
                    // Thermal erosion: move material down steep local gradients toward lower neighbors
                    f32 minN = prevHeights[idx];
                    for (i32 oz = -1; oz <= 1; ++oz) {
                        for (i32 ox = -1; ox <= 1; ++ox) {
                            const i32 nx = rx + ox;
                            const i32 nz = rz + oz;
                            if (nx >= 0 && nx < m_resolution && nz >= 0 && nz < m_resolution) {
                                minN = std::min(minN, prevHeights[static_cast<size_t>(nz * m_resolution + nx)]);
                            }
                        }
                    }
                    const f32 slope = prevHeights[idx] - minN;
                    if (slope > 0.06f) {
                        m_heights[idx] = prevHeights[idx] - slope * Clamp(0.35f * s * falloff, 0.0f, 0.6f);
                    }
                    break;
                }
                case TerrainBrushMode::Paint:
                    m_paintLayers[idx] = static_cast<u8>(Clamp(paintLayer, 0, 3));
                    break;
            }
        }
    }
    return modified;
}

std::string TerrainSystem::ExportHeightmapCsv() const {
    std::ostringstream oss;
    oss << m_resolution << ";" << m_worldExtent << ";";
    for (size_t i = 0; i < m_heights.size(); ++i) {
        if (i > 0) oss << ",";
        oss << m_heights[i];
    }
    oss << ";";
    for (size_t i = 0; i < m_paintLayers.size(); ++i) {
        if (i > 0) oss << ",";
        oss << static_cast<i32>(m_paintLayers[i]);
    }
    return oss.str();
}

bool TerrainSystem::ImportHeightmapCsv(const std::string& csv) {
    if (csv.empty()) return false;
    std::vector<std::string> parts;
    std::stringstream ss(csv);
    std::string seg;
    while (std::getline(ss, seg, ';')) parts.push_back(seg);
    if (parts.size() < 3) return false;

    const i32 res = std::atoi(parts[0].c_str());
    const f32 ext = static_cast<f32>(std::atof(parts[1].c_str()));
    if (res < 5 || res > 129 || ext < 4.0f) return false;

    std::vector<f32> nextH;
    nextH.reserve(static_cast<size_t>(res * res));
    std::stringstream hs(parts[2]);
    while (std::getline(hs, seg, ',')) {
        nextH.push_back(static_cast<f32>(std::atof(seg.c_str())));
    }
    if (nextH.size() != static_cast<size_t>(res * res)) return false;

    std::vector<u8> nextL(nextH.size(), 0u);
    if (parts.size() >= 4) {
        std::stringstream ls(parts[3]);
        size_t idx = 0;
        while (std::getline(ls, seg, ',') && idx < nextL.size()) {
            nextL[idx++] = static_cast<u8>(Clamp(std::atoi(seg.c_str()), 0, 3));
        }
    }

    PushUndoSnapshot();
    m_resolution = res;
    m_worldExtent = ext;
    m_heights = std::move(nextH);
    m_paintLayers = std::move(nextL);
    return true;
}

bool TerrainSystem::BuildTerrainMesh(Mesh& outMesh) const {
    if (m_heights.empty()) return false;

    const i32 n = m_resolution;
    const f32 span = m_worldExtent * 2.0f;
    std::vector<Vertex> vertices;
    vertices.reserve(static_cast<size_t>(n * n));

    static const Vec3 kLayerColors[4] = {
        {0.34f, 0.56f, 0.28f}, // 0: Grass
        {0.48f, 0.46f, 0.42f}, // 1: Rock
        {0.76f, 0.68f, 0.48f}, // 2: Sand
        {0.88f, 0.91f, 0.95f}, // 3: Snow
    };

    for (i32 rz = 0; rz < n; ++rz) {
        const f32 tz = static_cast<f32>(rz) / static_cast<f32>(n - 1);
        const f32 wz = -m_worldExtent + tz * span;
        for (i32 rx = 0; rx < n; ++rx) {
            const f32 tx = static_cast<f32>(rx) / static_cast<f32>(n - 1);
            const f32 wx = -m_worldExtent + tx * span;
            const f32 wy = SampleHeight(wx, wz);
            const Vec3 normal = SampleNormal(wx, wz);
            const size_t idx = static_cast<size_t>(rz * n + rx);
            const u8 layer = (idx < m_paintLayers.size()) ? (m_paintLayers[idx] & 3u) : 0u;
            const f32 heightFactor = Clamp((wy - m_groundY) * 0.18f + 0.85f, 0.55f, 1.15f);
            const Vec3 base = kLayerColors[layer];
            const Vec3 tint{
                Clamp(base.x * heightFactor, 0.1f, 1.0f),
                Clamp(base.y * heightFactor, 0.1f, 1.0f),
                Clamp(base.z * heightFactor, 0.1f, 1.0f),
            };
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
