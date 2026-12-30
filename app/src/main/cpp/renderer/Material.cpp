#include "renderer/Material.h"
#include <algorithm>

namespace asta {

MaterialLibrary::MaterialLibrary() {
    BuildDefaults();
}

void MaterialLibrary::BuildDefaults() {
    m_materials.clear();
    m_nextId = 1;

    // 1: M_AstaSlate (hero architectural metallic slate)
    {
        MaterialAsset m{};
        m.id = m_nextId++;
        m.name = "M_AstaSlate";
        m.baseColor = {0.22f, 0.56f, 0.82f};
        m.metallic = 0.45f;
        m.roughness = 0.32f;
        m.emissive = {0.0f, 0.0f, 0.0f};
        m.uvTiling = 1.0f;
        m_materials.push_back(std::move(m));
    }

    // 2: M_BrushedSteel
    {
        MaterialAsset m{};
        m.id = m_nextId++;
        m.name = "M_BrushedSteel";
        m.baseColor = {0.78f, 0.82f, 0.88f};
        m.metallic = 0.92f;
        m.roughness = 0.24f;
        m_materials.push_back(std::move(m));
    }

    // 3: M_FloorGrid
    {
        MaterialAsset m{};
        m.id = m_nextId++;
        m.name = "M_FloorGrid";
        m.baseColor = {0.82f, 0.86f, 0.92f};
        m.metallic = 0.08f;
        m.roughness = 0.78f;
        m.useCheckerPattern = true;
        m.uvTiling = 3.0f;
        m_materials.push_back(std::move(m));
    }

    // 4: M_ReactorCyan
    {
        MaterialAsset m{};
        m.id = m_nextId++;
        m.name = "M_ReactorCyan";
        m.baseColor = {0.14f, 0.68f, 0.94f};
        m.metallic = 0.25f;
        m.roughness = 0.22f;
        m.emissive = {0.06f, 0.24f, 0.34f};
        m_materials.push_back(std::move(m));
    }

    // 5: M_GoldAlloy
    {
        MaterialAsset m{};
        m.id = m_nextId++;
        m.name = "M_GoldAlloy";
        m.baseColor = {0.94f, 0.72f, 0.28f};
        m.metallic = 0.95f;
        m.roughness = 0.26f;
        m_materials.push_back(std::move(m));
    }

    // 6: M_MatteClay
    {
        MaterialAsset m{};
        m.id = m_nextId++;
        m.name = "M_MatteClay";
        m.baseColor = {0.68f, 0.65f, 0.62f};
        m.metallic = 0.02f;
        m.roughness = 0.86f;
        m_materials.push_back(std::move(m));
    }
}

u32 MaterialLibrary::CreateMaterial(const std::string& name, const Vec3& baseColor, f32 metallic, f32 roughness) {
    MaterialAsset m{};
    m.id = m_nextId++;
    m.name = name.empty() ? ("M_Material_" + std::to_string(m.id)) : name;
    m.baseColor = baseColor;
    m.metallic = Clamp(metallic, 0.0f, 1.0f);
    m.roughness = Clamp(roughness, 0.04f, 1.0f);
    m_materials.push_back(std::move(m));
    return m_materials.back().id;
}

bool MaterialLibrary::DeleteMaterial(u32 id) {
    if (m_materials.size() <= 1) return false;
    auto it = std::find_if(m_materials.begin(), m_materials.end(),
        [id](const MaterialAsset& m) { return m.id == id; });
    if (it == m_materials.end()) return false;
    m_materials.erase(it);
    return true;
}

MaterialAsset* MaterialLibrary::Find(u32 id) {
    for (auto& m : m_materials) {
        if (m.id == id) return &m;
    }
    return nullptr;
}

const MaterialAsset* MaterialLibrary::Find(u32 id) const {
    for (const auto& m : m_materials) {
        if (m.id == id) return &m;
    }
    return nullptr;
}

const MaterialAsset* MaterialLibrary::GetFallback() const {
    return m_materials.empty() ? nullptr : &m_materials.front();
}

void MaterialLibrary::Clear() {
    m_materials.clear();
    m_nextId = 1;
}

} // namespace asta
