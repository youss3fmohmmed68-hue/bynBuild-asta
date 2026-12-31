#pragma once

#include "core/Types.h"
#include "math/Vec.h"
#include <string>
#include <vector>

namespace asta {

struct MaterialAsset {
    u32 id = 0;
    std::string name;
    Vec3 baseColor{0.72f, 0.78f, 0.86f};
    f32 metallic = 0.25f;
    f32 roughness = 0.42f;
    f32 normalStrength = 1.0f;
    Vec3 emissive{0.0f, 0.0f, 0.0f};
    u32 albedoTextureId = 0;
    u32 normalTextureId = 0;
    u32 metallicRoughnessTextureId = 0;
    u32 occlusionTextureId = 0;
    u32 emissiveTextureId = 0;
    bool useCheckerPattern = false;
    bool doubleSided = false;
    f32 uvTiling = 1.0f;
    f32 alpha = 1.0f;
    f32 alphaCutoff = 0.0f;
};

class MaterialLibrary {
public:
    MaterialLibrary();

    void BuildDefaults();
    u32 CreateMaterial(const std::string& name, const Vec3& baseColor, f32 metallic, f32 roughness);
    bool DeleteMaterial(u32 id);

    MaterialAsset* Find(u32 id);
    const MaterialAsset* Find(u32 id) const;
    const MaterialAsset* GetFallback() const;
    const std::vector<MaterialAsset>& GetAll() const { return m_materials; }

    void Clear();

private:
    std::vector<MaterialAsset> m_materials;
    u32 m_nextId = 1;
};

} // namespace asta
