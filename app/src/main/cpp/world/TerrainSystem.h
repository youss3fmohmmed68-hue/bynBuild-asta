#pragma once

#include "core/Types.h"
#include "math/Vec.h"
#include "physics/PhysicsTypes.h"
#include "renderer/Mesh.h"
#include <vector>

namespace asta {

// World Ground & Heightfield Terrain representation supporting:
// - Flat analytical ground plane at y = m_groundY when heightfield terrain is disabled
// - Continuous bilinear heightfield sampling, surface normals, raycasting, and GPU Mesh generation when enabled
class TerrainSystem {
public:
    TerrainSystem() = default;

    void Initialize(i32 resolution = 33, f32 worldExtent = 14.0f, f32 heightScale = 1.65f);

    void SetEnabled(bool enabled) { m_enabled = enabled; }
    bool IsEnabled() const { return m_enabled; }

    void SetGroundLevel(f32 y) { m_groundY = y; }
    f32 GetGroundLevel() const { return m_groundY; }

    f32 GetWorldExtent() const { return m_worldExtent; }
    i32 GetResolution() const { return m_resolution; }

    // Samples ground/terrain height at world (x, z). Always returns valid ground height.
    f32 SampleHeight(f32 x, f32 z) const;
    Vec3 SampleNormal(f32 x, f32 z) const;

    // Raycast against the ground/heightfield surface.
    bool IntersectRay(const Ray& ray, f32 maxDistance, PhysicsRaycastHit& outHit) const;

    // Generates a renderable PBR Mesh matching the heightfield exactly.
    bool BuildTerrainMesh(Mesh& outMesh) const;

private:
    f32 EvaluateProceduralHeight(f32 x, f32 z) const;

    bool m_enabled = false;
    f32 m_groundY = 0.0f;
    i32 m_resolution = 33;
    f32 m_worldExtent = 14.0f; // Half-width in X and Z (total 28x28 m)
    f32 m_heightScale = 1.65f;
    std::vector<f32> m_heights;
};

} // namespace asta
