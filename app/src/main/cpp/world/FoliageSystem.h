#pragma once

#include "core/Types.h"
#include "math/Vec.h"
#include "world/TerrainSystem.h"
#include <string>
#include <vector>

namespace asta {

enum class FoliageType : i32 {
    Tree  = 0,
    Grass = 1,
    Rock  = 2,
    Bush  = 3
};

struct FoliageInstance {
    FoliageType type = FoliageType::Tree;
    Vec3 position{0.0f, 0.0f, 0.0f};
    f32 yawDeg = 0.0f;
    f32 scale = 1.0f;
};

class FoliageSystem {
public:
    FoliageSystem() = default;

    u32 PaintBrush(
        f32 centerX,
        f32 centerZ,
        f32 radius,
        i32 count,
        FoliageType type,
        bool randomRotation,
        bool randomScale,
        f32 minScale,
        f32 maxScale,
        const TerrainSystem& terrain
    );
    u32 EraseBrush(f32 centerX, f32 centerZ, f32 radius);
    void ResnapToTerrain(const TerrainSystem& terrain);
    void ClearAll();

    const std::vector<FoliageInstance>& GetInstances() const { return m_instances; }
    u32 GetInstanceCount() const { return static_cast<u32>(m_instances.size()); }

    std::string ExportCsv() const;
    bool ImportCsv(const std::string& csv);

private:
    f32 NextRand01();

    std::vector<FoliageInstance> m_instances;
    u32 m_rngState = 0xA57A1001u;
    static constexpr size_t kMaxInstances = 1500;
};

} // namespace asta
