#pragma once

#include "core/Types.h"
#include "math/Vec.h"
#include <algorithm>
#include <cmath>
#include <unordered_map>
#include <unordered_set>
#include <utility>
#include <vector>

namespace asta {

// Uniform 3D Spatial Hash Grid for broadphase collision pairs, raycast acceleration,
// and large-scene spatial queries.
class SpatialGrid {
public:
    void Clear(f32 cellSize = 3.0f) {
        m_cellSize = std::max(0.25f, cellSize);
        m_invCellSize = 1.0f / m_cellSize;
        m_cells.clear();
        m_entries.clear();
    }

    void Insert(u32 id, const Vec3& minB, const Vec3& maxB) {
        const Entry entry{id, minB, maxB};
        m_entries.push_back(entry);

        const i32 minX = ToCellCoord(minB.x);
        const i32 minY = ToCellCoord(minB.y);
        const i32 minZ = ToCellCoord(minB.z);
        const i32 maxX = ToCellCoord(maxB.x);
        const i32 maxY = ToCellCoord(maxB.y);
        const i32 maxZ = ToCellCoord(maxB.z);

        // Guard oversized objects (e.g. giant ground plane) from flooding thousands of cells;
        // oversized items are tracked in m_largeEntities and always tested cleanly.
        const i64 span = static_cast<i64>(maxX - minX + 1) *
                         static_cast<i64>(maxY - minY + 1) *
                         static_cast<i64>(maxZ - minZ + 1);
        if (span > 256) {
            m_largeEntities.push_back(entry);
            return;
        }

        for (i32 ix = minX; ix <= maxX; ++ix) {
            for (i32 iy = minY; iy <= maxY; ++iy) {
                for (i32 iz = minZ; iz <= maxZ; ++iz) {
                    m_cells[PackKey(ix, iy, iz)].push_back(id);
                }
            }
        }
    }

    void ClearWithLargeReset(f32 cellSize = 3.0f) {
        Clear(cellSize);
        m_largeEntities.clear();
    }

    void QueryAABB(const Vec3& minB, const Vec3& maxB, std::vector<u32>& outIds) const {
        outIds.clear();
        std::unordered_set<u32> seen;

        for (const Entry& le : m_largeEntities) {
            if (AabbOverlaps(le.minB, le.maxB, minB, maxB) && seen.insert(le.id).second) {
                outIds.push_back(le.id);
            }
        }

        const i32 minX = ToCellCoord(minB.x);
        const i32 minY = ToCellCoord(minB.y);
        const i32 minZ = ToCellCoord(minB.z);
        const i32 maxX = ToCellCoord(maxB.x);
        const i32 maxY = ToCellCoord(maxB.y);
        const i32 maxZ = ToCellCoord(maxB.z);

        for (i32 ix = minX; ix <= maxX; ++ix) {
            for (i32 iy = minY; iy <= maxY; ++iy) {
                for (i32 iz = minZ; iz <= maxZ; ++iz) {
                    const auto it = m_cells.find(PackKey(ix, iy, iz));
                    if (it == m_cells.end()) continue;
                    for (u32 id : it->second) {
                        if (seen.insert(id).second) {
                            outIds.push_back(id);
                        }
                    }
                }
            }
        }
    }

    // 3D DDA voxel traversal along the ray up to maxDistance.
    void QueryRay(const Ray& ray, f32 maxDistance, std::vector<u32>& outIds) const {
        outIds.clear();
        std::unordered_set<u32> seen;

        for (const Entry& le : m_largeEntities) {
            f32 d = 0.0f;
            if (IntersectRayAABB(ray, le.minB, le.maxB, d) && d <= maxDistance && seen.insert(le.id).second) {
                outIds.push_back(le.id);
            }
        }

        const Vec3 dir = ray.direction.Normalized();
        if (dir.LengthSq() < 1e-8f) return;

        i32 ix = ToCellCoord(ray.origin.x);
        i32 iy = ToCellCoord(ray.origin.y);
        i32 iz = ToCellCoord(ray.origin.z);

        const i32 stepX = (dir.x > 0.0f) ? 1 : (dir.x < 0.0f ? -1 : 0);
        const i32 stepY = (dir.y > 0.0f) ? 1 : (dir.y < 0.0f ? -1 : 0);
        const i32 stepZ = (dir.z > 0.0f) ? 1 : (dir.z < 0.0f ? -1 : 0);

        auto initTMax = [&](f32 origin, f32 d, i32 cell, i32 step) -> f32 {
            if (step == 0) return 1e30f;
            const f32 nextBoundary = static_cast<f32>(cell + (step > 0 ? 1 : 0)) * m_cellSize;
            return (nextBoundary - origin) / d;
        };
        auto calcTDelta = [&](f32 d) -> f32 {
            return (std::fabs(d) > 1e-6f) ? (m_cellSize / std::fabs(d)) : 1e30f;
        };

        f32 tMaxX = initTMax(ray.origin.x, dir.x, ix, stepX);
        f32 tMaxY = initTMax(ray.origin.y, dir.y, iy, stepY);
        f32 tMaxZ = initTMax(ray.origin.z, dir.z, iz, stepZ);

        const f32 tDeltaX = calcTDelta(dir.x);
        const f32 tDeltaY = calcTDelta(dir.y);
        const f32 tDeltaZ = calcTDelta(dir.z);

        f32 traveled = 0.0f;
        constexpr i32 kMaxSteps = 256;
        for (i32 step = 0; step < kMaxSteps && traveled <= maxDistance; ++step) {
            const auto it = m_cells.find(PackKey(ix, iy, iz));
            if (it != m_cells.end()) {
                for (u32 id : it->second) {
                    if (seen.insert(id).second) {
                        outIds.push_back(id);
                    }
                }
            }

            if (tMaxX < tMaxY) {
                if (tMaxX < tMaxZ) {
                    traveled = tMaxX;
                    ix += stepX;
                    tMaxX += tDeltaX;
                } else {
                    traveled = tMaxZ;
                    iz += stepZ;
                    tMaxZ += tDeltaZ;
                }
            } else {
                if (tMaxY < tMaxZ) {
                    traveled = tMaxY;
                    iy += stepY;
                    tMaxY += tDeltaY;
                } else {
                    traveled = tMaxZ;
                    iz += stepZ;
                    tMaxZ += tDeltaZ;
                }
            }
        }
    }

    // Emits deduplicated candidate broadphase pairs (idA < idB).
    void GatherCandidatePairs(std::vector<std::pair<u32, u32>>& outPairs) const {
        outPairs.clear();
        std::unordered_set<u64> pairSet;

        auto addPair = [&](u32 a, u32 b) {
            if (a == b) return;
            const u32 lo = std::min(a, b);
            const u32 hi = std::max(a, b);
            const u64 key = (static_cast<u64>(lo) << 32) | static_cast<u64>(hi);
            if (pairSet.insert(key).second) {
                outPairs.emplace_back(lo, hi);
            }
        };

        for (const auto& kv : m_cells) {
            const auto& bucket = kv.second;
            const size_t n = bucket.size();
            for (size_t i = 0; i < n; ++i) {
                for (size_t j = i + 1; j < n; ++j) {
                    addPair(bucket[i], bucket[j]);
                }
            }
        }

        // Pair large entities (e.g. floor planes) against all entries
        for (const Entry& le : m_largeEntities) {
            for (const Entry& e : m_entries) {
                if (AabbOverlaps(le.minB, le.maxB, e.minB, e.maxB)) {
                    addPair(le.id, e.id);
                }
            }
        }
    }

    u32 GetCellCount() const { return static_cast<u32>(m_cells.size()); }
    size_t GetEntryCount() const { return m_entries.size(); }

private:
    struct Entry {
        u32 id;
        Vec3 minB;
        Vec3 maxB;
    };

    static bool AabbOverlaps(const Vec3& aMin, const Vec3& aMax, const Vec3& bMin, const Vec3& bMax) {
        return aMin.x <= bMax.x && aMax.x >= bMin.x &&
               aMin.y <= bMax.y && aMax.y >= bMin.y &&
               aMin.z <= bMax.z && aMax.z >= bMin.z;
    }

    i32 ToCellCoord(f32 v) const {
        return static_cast<i32>(std::floor(v * m_invCellSize));
    }

    static u64 PackKey(i32 x, i32 y, i32 z) {
        // Offset by 2^19 to safely encode signed coords in 21 bits each (63 bits total)
        const u64 ux = static_cast<u64>(x + 524288) & 0x1FFFFFu;
        const u64 uy = static_cast<u64>(y + 524288) & 0x1FFFFFu;
        const u64 uz = static_cast<u64>(z + 524288) & 0x1FFFFFu;
        return (ux << 42) | (uy << 21) | uz;
    }

    f32 m_cellSize = 3.0f;
    f32 m_invCellSize = 1.0f / 3.0f;
    std::unordered_map<u64, std::vector<u32>> m_cells;
    std::vector<Entry> m_entries;
    std::vector<Entry> m_largeEntities;
};

} // namespace asta
