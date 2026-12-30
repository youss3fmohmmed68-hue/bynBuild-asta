#pragma once

#include "core/Types.h"
#include "math/Vec.h"
#include "scene/Transform.h"
#include <string>

namespace asta {

struct LightComponent {
    Vec3 color{1.0f, 0.97f, 0.92f};
    f32 intensity = 2.4f;
    f32 range = 10.0f;
    f32 innerConeDeg = 18.0f;
    f32 outerConeDeg = 32.0f;
    bool castShadows = true;
};

struct Entity {
    u32 id = 0;
    u32 parentId = 0; // 0 = root
    std::string name;
    EntityType type = EntityType::Cube;
    Transform transform{};
    u32 materialId = 1;
    u32 customMeshId = 0;
    LightComponent light{};
    bool visible = true;
    bool castShadows = true;
    bool receiveShadows = true;
    bool autoRotate = false;
    Vec3 autoRotateSpeedDegPerSec{0.0f, 20.0f, 0.0f};
};

} // namespace asta
