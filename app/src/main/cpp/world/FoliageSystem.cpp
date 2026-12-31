#include "world/FoliageSystem.h"
#include <algorithm>
#include <cmath>
#include <cstdlib>
#include <sstream>

namespace asta {

f32 FoliageSystem::NextRand01() {
    m_rngState ^= (m_rngState << 13);
    m_rngState ^= (m_rngState >> 17);
    m_rngState ^= (m_rngState << 5);
    return static_cast<f32>(m_rngState & 0x00FFFFFFu) / static_cast<f32>(0x01000000u);
}

u32 FoliageSystem::PaintBrush(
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
) {
    const f32 r = std::max(0.5f, radius);
    const i32 toSpawn = Clamp(count, 1, 64);
    const f32 lo = std::max(0.2f, minScale);
    const f32 hi = std::max(lo, maxScale);
    u32 added = 0;

    for (i32 i = 0; i < toSpawn; ++i) {
        if (m_instances.size() >= kMaxInstances) break;
        const f32 ang = NextRand01() * 6.2831853f;
        const f32 dist = std::sqrt(NextRand01()) * r;
        const f32 wx = centerX + std::cos(ang) * dist;
        const f32 wz = centerZ + std::sin(ang) * dist;
        const f32 wy = terrain.SampleHeight(wx, wz);

        FoliageInstance inst;
        inst.type = type;
        inst.position = {wx, wy, wz};
        inst.yawDeg = randomRotation ? (NextRand01() * 360.0f) : 0.0f;
        inst.scale = randomScale ? (lo + NextRand01() * (hi - lo)) : ((lo + hi) * 0.5f);
        m_instances.push_back(inst);
        ++added;
    }
    return added;
}

u32 FoliageSystem::EraseBrush(f32 centerX, f32 centerZ, f32 radius) {
    const f32 rSq = radius * radius;
    const size_t before = m_instances.size();
    m_instances.erase(
        std::remove_if(m_instances.begin(), m_instances.end(), [&](const FoliageInstance& inst) {
            const f32 dx = inst.position.x - centerX;
            const f32 dz = inst.position.z - centerZ;
            return (dx * dx + dz * dz) <= rSq;
        }),
        m_instances.end()
    );
    return static_cast<u32>(before - m_instances.size());
}

void FoliageSystem::ResnapToTerrain(const TerrainSystem& terrain) {
    for (FoliageInstance& inst : m_instances) {
        inst.position.y = terrain.SampleHeight(inst.position.x, inst.position.z);
    }
}

void FoliageSystem::ClearAll() {
    m_instances.clear();
}

std::string FoliageSystem::ExportCsv() const {
    std::ostringstream oss;
    for (size_t i = 0; i < m_instances.size(); ++i) {
        if (i > 0) oss << ";";
        const auto& f = m_instances[i];
        oss << static_cast<i32>(f.type) << ","
            << f.position.x << "," << f.position.y << "," << f.position.z << ","
            << f.yawDeg << "," << f.scale;
    }
    return oss.str();
}

bool FoliageSystem::ImportCsv(const std::string& csv) {
    m_instances.clear();
    if (csv.empty()) return true;
    std::stringstream ss(csv);
    std::string entry;
    while (std::getline(ss, entry, ';')) {
        if (entry.empty() || m_instances.size() >= kMaxInstances) continue;
        std::vector<std::string> fields;
        std::stringstream es(entry);
        std::string f;
        while (std::getline(es, f, ',')) fields.push_back(f);
        if (fields.size() < 6) continue;
        FoliageInstance inst;
        inst.type = static_cast<FoliageType>(Clamp(std::atoi(fields[0].c_str()), 0, 3));
        inst.position = {
            static_cast<f32>(std::atof(fields[1].c_str())),
            static_cast<f32>(std::atof(fields[2].c_str())),
            static_cast<f32>(std::atof(fields[3].c_str())),
        };
        inst.yawDeg = static_cast<f32>(std::atof(fields[4].c_str()));
        inst.scale = Clamp(static_cast<f32>(std::atof(fields[5].c_str())), 0.2f, 5.0f);
        m_instances.push_back(inst);
    }
    return true;
}

} // namespace asta
