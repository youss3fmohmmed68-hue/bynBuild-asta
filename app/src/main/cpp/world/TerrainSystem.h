#pragma once

#include "core/Types.h"
#include "math/Vec.h"
#include "physics/PhysicsTypes.h"
#include "renderer/Mesh.h"
#include <string>
#include <vector>

namespace asta {

enum class TerrainBrushMode : i32 {
    Raise   = 0,
    Lower   = 1,
    Smooth  = 2,
    Flatten = 3,
    Noise   = 4,
    Erosion = 5,
    Paint   = 6
};

// World Ground & Heightfield Terrain representation supporting:
// - Flat analytical ground plane at y = m_groundY when heightfield terrain is disabled
// - Continuous bilinear heightfield sampling, surface normals, raycasting, and GPU Mesh generation
// - ASTA 1.0 Landscape sculpting brushes, 4-layer paint splat weights, Undo/Redo stack, and CSV save/load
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

    // Generates a renderable PBR Mesh matching the heightfield and layer paint weights exactly.
    bool BuildTerrainMesh(Mesh& outMesh) const;

    // ASTA 1.0 Landscape Editing & Undo/Redo
    bool ApplyBrush(
        f32 worldX,
        f32 worldZ,
        f32 radius,
        f32 strength,
        TerrainBrushMode mode,
        i32 paintLayer = 0,
        bool pushUndo = true
    );
    void PushUndoSnapshot();
    bool Undo();
    bool Redo();
    bool CanUndo() const { return !m_undoStack.empty(); }
    bool CanRedo() const { return !m_redoStack.empty(); }
    void FlattenAll(f32 heightY = 0.0f);
    void ResetProcedural();

    std::string ExportHeightmapCsv() const;
    bool ImportHeightmapCsv(const std::string& csv);

private:
    struct Snapshot {
        std::vector<f32> heights;
        std::vector<u8> paintLayers; // 1 byte layer index per vertex (0=Grass, 1=Rock, 2=Sand, 3=Snow)
    };

    f32 EvaluateProceduralHeight(f32 x, f32 z) const;
    void ApplySnapshot(const Snapshot& snap);

    bool m_enabled = false;
    f32 m_groundY = 0.0f;
    i32 m_resolution = 33;
    f32 m_worldExtent = 14.0f; // Half-width in X and Z (total 28x28 m)
    f32 m_heightScale = 1.65f;
    std::vector<f32> m_heights;
    std::vector<u8> m_paintLayers;
    std::vector<Snapshot> m_undoStack;
    std::vector<Snapshot> m_redoStack;
    static constexpr size_t kMaxUndoSnapshots = 24;
};

} // namespace asta
