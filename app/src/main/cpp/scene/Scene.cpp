#include "scene/Scene.h"
#include <algorithm>
#include <cmath>

namespace asta {

void Scene::BuildDefaultEditorScene() {
    Clear();

    // Root Group: Environment
    const u32 envGroupId = CreateEntity("Environment", EntityType::Group, 0);

    // Shadow-receiving ground plane
    const u32 floorId = CreateEntity("Floor_Plane", EntityType::Plane, envGroupId);
    if (Entity* floor = FindEntity(floorId)) {
        floor->transform.position = {0.0f, 0.0f, 0.0f};
        floor->transform.scale = {1.0f, 1.0f, 1.0f};
        floor->materialId = 3; // M_FloorGrid
        floor->castShadows = false;
        floor->receiveShadows = true;
    }

    // Root Group: Actors
    const u32 actorsGroupId = CreateEntity("Scene_Actors", EntityType::Group, 0);

    // Hero PBR Cube
    const u32 cubeId = CreateEntity("ASTA_HeroCube", EntityType::Cube, actorsGroupId);
    if (Entity* cube = FindEntity(cubeId)) {
        cube->transform.position = {0.0f, 0.95f, 0.0f};
        cube->transform.rotationDeg = {0.0f, -28.0f, 0.0f};
        cube->transform.scale = {1.0f, 1.0f, 1.0f};
        cube->materialId = 1; // M_AstaSlate
        cube->autoRotate = true;
        cube->autoRotateSpeedDegPerSec = {0.0f, 20.0f, 0.0f};
    }

    // Metallic Sphere showcasing GGX specular reflections
    const u32 sphereId = CreateEntity("PBR_ChromeSphere", EntityType::Sphere, actorsGroupId);
    if (Entity* sphere = FindEntity(sphereId)) {
        sphere->transform.position = {2.1f, 0.78f, -0.45f};
        sphere->materialId = 2; // M_BrushedSteel
    }

    // Gold Alloy Cylinder
    const u32 cylId = CreateEntity("Gold_Cylinder", EntityType::Cylinder, actorsGroupId);
    if (Entity* cyl = FindEntity(cylId)) {
        cyl->transform.position = {-2.05f, 0.75f, 0.4f};
        cyl->materialId = 5; // M_GoldAlloy
    }

    // Matte Cone
    const u32 coneId = CreateEntity("Clay_Cone", EntityType::Cone, actorsGroupId);
    if (Entity* cone = FindEntity(coneId)) {
        cone->transform.position = {-0.8f, 0.8f, -2.0f};
        cone->materialId = 6; // M_MatteClay
    }

    // Root Group: Lighting
    const u32 lightGroupId = CreateEntity("Lighting", EntityType::Group, 0);

    // Primary Sun / Directional Light (Shadow Caster)
    const u32 dirLightId = CreateEntity("Sun_DirectionalLight", EntityType::DirectionalLight, lightGroupId);
    if (Entity* dir = FindEntity(dirLightId)) {
        dir->transform.position = {4.0f, 6.0f, 4.0f};
        dir->transform.rotationDeg = {-48.0f, 38.0f, 0.0f};
        dir->light.color = {1.0f, 0.96f, 0.90f};
        dir->light.intensity = 2.6f;
        dir->light.castShadows = true;
    }

    // Warm Accent Point Light
    const u32 pointId = CreateEntity("Warm_PointLight", EntityType::PointLight, lightGroupId);
    if (Entity* pt = FindEntity(pointId)) {
        pt->transform.position = {-2.4f, 2.3f, 2.1f};
        pt->light.color = {1.0f, 0.68f, 0.38f};
        pt->light.intensity = 6.5f;
        pt->light.range = 10.0f;
    }

    // Cool Rim Spot Light
    const u32 spotId = CreateEntity("Rim_SpotLight", EntityType::SpotLight, lightGroupId);
    if (Entity* sp = FindEntity(spotId)) {
        sp->transform.position = {2.8f, 3.0f, -2.6f};
        sp->transform.rotationDeg = {-42.0f, -135.0f, 0.0f};
        sp->light.color = {0.32f, 0.82f, 1.0f};
        sp->light.intensity = 10.0f;
        sp->light.range = 12.0f;
        sp->light.innerConeDeg = 18.0f;
        sp->light.outerConeDeg = 38.0f;
    }

    m_selectedEntityId = cubeId;
}

void Scene::BuildGraphicsValidationScene() {
    Clear();

    const u32 envGroup = CreateEntity("Validation_Env", EntityType::Group, 0);
    const u32 floorId = CreateEntity("Shadow_Floor", EntityType::Plane, envGroup);
    if (Entity* floor = FindEntity(floorId)) {
        floor->transform.position = {0.0f, 0.0f, 0.0f};
        floor->transform.scale = {1.35f, 1.0f, 1.35f};
        floor->materialId = 3; // M_FloorGrid
        floor->castShadows = false;
        floor->receiveShadows = true;
    }

    const u32 pbrGroup = CreateEntity("PBR_Matrix", EntityType::Group, 0);
    // Row 1: Metallic / Roughness spheres (materials 1, 2, 5, 6, 4)
    const u32 sphereMats[5] = {6, 1, 4, 2, 5};
    const char* sphereNames[5] = {
        "Sphere_MatteClay", "Sphere_SlatePBR", "Sphere_EmissiveCyan",
        "Sphere_BrushedSteel", "Sphere_GoldAlloy"
    };
    u32 firstSelectId = 0;
    for (i32 i = 0; i < 5; ++i) {
        const u32 id = CreateEntity(sphereNames[i], EntityType::Sphere, pbrGroup);
        if (Entity* e = FindEntity(id)) {
            e->transform.position = {-3.6f + static_cast<f32>(i) * 1.8f, 0.85f, -1.6f};
            e->materialId = sphereMats[i];
            e->castShadows = true;
            e->receiveShadows = true;
            if (i == 2) firstSelectId = id;
        }
    }

    // Row 2: Normal-mapped Cube + Cylinder + Cone + Roughness blocks
    const u32 normCube = CreateEntity("NormalMap_BrickCube", EntityType::Cube, pbrGroup);
    if (Entity* e = FindEntity(normCube)) {
        e->transform.position = {0.0f, 0.95f, 1.1f};
        e->transform.rotationDeg = {0.0f, -22.0f, 0.0f};
        e->materialId = 7; // Assigned normal-mapped validation material in Engine::LoadValidationScene
        e->autoRotate = true;
        e->autoRotateSpeedDegPerSec = {0.0f, 18.0f, 0.0f};
        firstSelectId = normCube;
    }

    const u32 cylL = CreateEntity("Metal_Cylinder", EntityType::Cylinder, pbrGroup);
    if (Entity* e = FindEntity(cylL)) {
        e->transform.position = {-2.2f, 0.78f, 1.2f};
        e->materialId = 5;
    }

    const u32 coneR = CreateEntity("Rough_Cone", EntityType::Cone, pbrGroup);
    if (Entity* e = FindEntity(coneR)) {
        e->transform.position = {2.2f, 0.82f, 1.2f};
        e->materialId = 6;
    }

    const u32 lightGroup = CreateEntity("Validation_Lights", EntityType::Group, 0);
    const u32 dirId = CreateEntity("Sun_KeyLight", EntityType::DirectionalLight, lightGroup);
    if (Entity* d = FindEntity(dirId)) {
        d->transform.position = {4.5f, 7.0f, 4.5f};
        d->transform.rotationDeg = {-50.0f, 36.0f, 0.0f};
        d->light.color = {1.0f, 0.96f, 0.90f};
        d->light.intensity = 2.5f;
        d->light.castShadows = true;
    }

    const u32 ptWarm = CreateEntity("Point_WarmAmber", EntityType::PointLight, lightGroup);
    if (Entity* p = FindEntity(ptWarm)) {
        p->transform.position = {-3.2f, 2.2f, 1.8f};
        p->light.color = {1.0f, 0.62f, 0.28f};
        p->light.intensity = 7.5f;
        p->light.range = 11.0f;
    }

    const u32 ptCool = CreateEntity("Point_CoolBlue", EntityType::PointLight, lightGroup);
    if (Entity* p = FindEntity(ptCool)) {
        p->transform.position = {3.2f, 2.2f, 1.8f};
        p->light.color = {0.28f, 0.72f, 1.0f};
        p->light.intensity = 7.5f;
        p->light.range = 11.0f;
    }

    const u32 sp1 = CreateEntity("Spot_RimMagenta", EntityType::SpotLight, lightGroup);
    if (Entity* s = FindEntity(sp1)) {
        s->transform.position = {-2.8f, 3.4f, -3.2f};
        s->transform.rotationDeg = {-42.0f, 145.0f, 0.0f};
        s->light.color = {0.95f, 0.35f, 0.72f};
        s->light.intensity = 11.0f;
        s->light.range = 13.0f;
        s->light.innerConeDeg = 16.0f;
        s->light.outerConeDeg = 38.0f;
    }

    const u32 sp2 = CreateEntity("Spot_RimEmerald", EntityType::SpotLight, lightGroup);
    if (Entity* s = FindEntity(sp2)) {
        s->transform.position = {2.8f, 3.4f, -3.2f};
        s->transform.rotationDeg = {-42.0f, -145.0f, 0.0f};
        s->light.color = {0.26f, 0.92f, 0.62f};
        s->light.intensity = 11.0f;
        s->light.range = 13.0f;
        s->light.innerConeDeg = 16.0f;
        s->light.outerConeDeg = 38.0f;
    }

    m_selectedEntityId = firstSelectId;
}

void Scene::BuildStressTestScene(i32 targetMeshCount) {
    Clear();
    const i32 count = Clamp(targetMeshCount, 1, 1500);

    const u32 envGroup = CreateEntity("Stress_Env", EntityType::Group, 0);
    const u32 floorId = CreateEntity("Stress_Floor", EntityType::Plane, envGroup);
    if (Entity* floor = FindEntity(floorId)) {
        const f32 floorScale = Clamp(static_cast<f32>(std::sqrt(static_cast<f32>(count))) * 0.24f, 1.4f, 6.0f);
        floor->transform.position = {0.0f, 0.0f, 0.0f};
        floor->transform.scale = {floorScale, 1.0f, floorScale};
        floor->materialId = 3; // M_FloorGrid
        floor->castShadows = false;
        floor->receiveShadows = true;
    }

    const u32 actorsGroup = CreateEntity("Stress_Actors", EntityType::Group, 0);
    m_entities.reserve(static_cast<size_t>(count) + 12);

    const i32 cols = std::max(1, static_cast<i32>(std::ceil(std::sqrt(static_cast<f32>(count)))));
    const i32 rows = std::max(1, (count + cols - 1) / cols);
    const f32 spacing = 2.05f;
    const f32 halfW = static_cast<f32>(cols - 1) * spacing * 0.5f;
    const f32 halfD = static_cast<f32>(rows - 1) * spacing * 0.5f;

    const EntityType types[4] = {
        EntityType::Cube, EntityType::Sphere, EntityType::Cylinder, EntityType::Cone
    };
    // Mix matte, slate, emissive, brushed steel, gold alloy, and normal-mapped brick (id 7)
    const u32 mats[6] = {1, 2, 4, 5, 6, 7};

    u32 firstMeshId = 0;
    for (i32 i = 0; i < count; ++i) {
        const i32 col = i % cols;
        const i32 row = i / cols;
        const f32 x = static_cast<f32>(col) * spacing - halfW;
        const f32 z = static_cast<f32>(row) * spacing - halfD;
        const EntityType t = types[i % 4];
        const u32 id = CreateEntity("StressObj_" + std::to_string(i + 1), t, actorsGroup);
        if (Entity* e = FindEntity(id)) {
            e->transform.position = {x, 0.72f, z};
            e->transform.scale = {0.72f, 0.72f, 0.72f};
            e->transform.rotationDeg = {0.0f, static_cast<f32>((i * 23) % 360), 0.0f};
            e->materialId = mats[i % 6];
            e->castShadows = true;
            e->receiveShadows = true;
            // Animate ~20% of objects during soak/play stress runs
            if ((i % 5) == 0) {
                e->autoRotate = true;
                e->autoRotateSpeedDegPerSec = {0.0f, 18.0f + static_cast<f32>(i % 4) * 7.0f, 0.0f};
            }
            if (i == 0) firstMeshId = id;
        }
    }

    // Saturate all supported shader lights: 1 Directional + 4 Point + 2 Spot
    const u32 lightGroup = CreateEntity("Stress_Lights", EntityType::Group, 0);
    const u32 dirId = CreateEntity("Sun_KeyLight", EntityType::DirectionalLight, lightGroup);
    if (Entity* d = FindEntity(dirId)) {
        d->transform.position = {6.0f, 10.0f, 6.0f};
        d->transform.rotationDeg = {-50.0f, 36.0f, 0.0f};
        d->light.color = {1.0f, 0.96f, 0.90f};
        d->light.intensity = 2.4f;
        d->light.castShadows = true;
    }

    const f32 lightRadius = std::max(halfW, halfD) * 0.65f + 2.0f;
    const Vec3 ptColors[4] = {
        {1.0f, 0.60f, 0.25f},
        {0.25f, 0.72f, 1.0f},
        {0.95f, 0.35f, 0.70f},
        {0.30f, 0.95f, 0.58f},
    };
    const f32 ptOffsets[4][2] = {
        {-1.0f, -1.0f}, {1.0f, -1.0f}, {-1.0f, 1.0f}, {1.0f, 1.0f}
    };
    for (i32 i = 0; i < 4; ++i) {
        const u32 pid = CreateEntity("Stress_PointLight_" + std::to_string(i + 1), EntityType::PointLight, lightGroup);
        if (Entity* p = FindEntity(pid)) {
            p->transform.position = {ptOffsets[i][0] * lightRadius, 3.2f, ptOffsets[i][1] * lightRadius};
            p->light.color = ptColors[i];
            p->light.intensity = 10.0f;
            p->light.range = lightRadius * 2.4f;
        }
    }

    const u32 sp1 = CreateEntity("Stress_SpotLight_1", EntityType::SpotLight, lightGroup);
    if (Entity* s = FindEntity(sp1)) {
        s->transform.position = {-lightRadius * 0.8f, 6.0f, -lightRadius * 0.8f};
        s->transform.rotationDeg = {-45.0f, 135.0f, 0.0f};
        s->light.color = {0.42f, 0.82f, 1.0f};
        s->light.intensity = 14.0f;
        s->light.range = lightRadius * 3.0f;
        s->light.innerConeDeg = 18.0f;
        s->light.outerConeDeg = 42.0f;
    }

    const u32 sp2 = CreateEntity("Stress_SpotLight_2", EntityType::SpotLight, lightGroup);
    if (Entity* s = FindEntity(sp2)) {
        s->transform.position = {lightRadius * 0.8f, 6.0f, lightRadius * 0.8f};
        s->transform.rotationDeg = {-45.0f, -45.0f, 0.0f};
        s->light.color = {1.0f, 0.56f, 0.34f};
        s->light.intensity = 14.0f;
        s->light.range = lightRadius * 3.0f;
        s->light.innerConeDeg = 18.0f;
        s->light.outerConeDeg = 42.0f;
    }

    m_selectedEntityId = firstMeshId;
}

void Scene::Clear() {
    m_entities.clear();
    m_playSnapshot.clear();
    m_selectedEntityId = 0;
    m_nextEntityId = 1;
}

void Scene::Update(f32 deltaTime, bool isPlaying) {
    if (!isPlaying || deltaTime <= 0.0f) return;

    for (Entity& entity : m_entities) {
        if (!entity.autoRotate) continue;
        entity.transform.rotationDeg.x += entity.autoRotateSpeedDegPerSec.x * deltaTime;
        entity.transform.rotationDeg.y += entity.autoRotateSpeedDegPerSec.y * deltaTime;
        entity.transform.rotationDeg.z += entity.autoRotateSpeedDegPerSec.z * deltaTime;
        auto wrapDeg = [](f32 a) -> f32 {
            while (a > 180.0f) a -= 360.0f;
            while (a < -180.0f) a += 360.0f;
            return a;
        };
        entity.transform.rotationDeg.x = wrapDeg(entity.transform.rotationDeg.x);
        entity.transform.rotationDeg.y = wrapDeg(entity.transform.rotationDeg.y);
        entity.transform.rotationDeg.z = wrapDeg(entity.transform.rotationDeg.z);
    }
}

u32 Scene::CreateEntity(const std::string& name, EntityType type, u32 parentId) {
    Entity e{};
    e.id = m_nextEntityId++;
    e.parentId = parentId;
    e.name = name.empty() ? ("Actor_" + std::to_string(e.id)) : name;
    e.type = type;

    if (type == EntityType::Plane) {
        e.castShadows = false;
        e.receiveShadows = true;
        e.materialId = 3;
    } else if (type == EntityType::PointLight) {
        e.transform.position = {0.0f, 2.5f, 2.0f};
        e.light.color = {1.0f, 0.85f, 0.65f};
        e.light.intensity = 6.0f;
        e.light.range = 10.0f;
        e.castShadows = false;
    } else if (type == EntityType::SpotLight) {
        e.transform.position = {2.5f, 3.2f, 2.5f};
        e.transform.rotationDeg = {-45.0f, -45.0f, 0.0f};
        e.light.color = {0.45f, 0.85f, 1.0f};
        e.light.intensity = 9.0f;
        e.light.range = 12.0f;
        e.castShadows = false;
    } else if (type == EntityType::DirectionalLight) {
        e.transform.position = {4.0f, 6.0f, 4.0f};
        e.transform.rotationDeg = {-48.0f, 38.0f, 0.0f};
        e.light.color = {1.0f, 0.96f, 0.90f};
        e.light.intensity = 2.4f;
        e.castShadows = true;
    } else if (type != EntityType::Group) {
        e.transform.position = {0.0f, 0.9f, 0.0f};
        e.materialId = 1;
    }

    m_entities.push_back(std::move(e));
    return m_entities.back().id;
}

bool Scene::DeleteEntity(u32 id) {
    if (!FindEntity(id)) return false;

    // Collect entity and all descendants recursively.
    std::vector<u32> toRemove;
    toRemove.push_back(id);
    bool added = true;
    while (added) {
        added = false;
        for (const Entity& e : m_entities) {
            if (std::find(toRemove.begin(), toRemove.end(), e.id) != toRemove.end()) continue;
            if (std::find(toRemove.begin(), toRemove.end(), e.parentId) != toRemove.end()) {
                toRemove.push_back(e.id);
                added = true;
            }
        }
    }

    m_entities.erase(
        std::remove_if(m_entities.begin(), m_entities.end(), [&](const Entity& e) {
            return std::find(toRemove.begin(), toRemove.end(), e.id) != toRemove.end();
        }),
        m_entities.end()
    );

    if (std::find(toRemove.begin(), toRemove.end(), m_selectedEntityId) != toRemove.end()) {
        m_selectedEntityId = m_entities.empty() ? 0 : m_entities.front().id;
    }
    return true;
}

u32 Scene::DuplicateEntity(u32 id) {
    const Entity* src = FindEntity(id);
    if (!src) return 0;

    Entity copy = *src;
    copy.id = m_nextEntityId++;
    copy.name = src->name + "_Copy";
    if (copy.type != EntityType::Group) {
        copy.transform.position.x += 1.2f;
    }
    m_entities.push_back(std::move(copy));
    m_selectedEntityId = m_entities.back().id;
    return m_selectedEntityId;
}

bool Scene::ReparentEntity(u32 id, u32 newParentId) {
    if (id == newParentId) return false;
    Entity* e = FindEntity(id);
    if (!e) return false;
    if (newParentId != 0) {
        u32 cursor = newParentId;
        i32 guard = 0;
        while (cursor != 0 && guard++ < 64) {
            if (cursor == id) return false; // Prevent cycle
            const Entity* p = FindEntity(cursor);
            cursor = p ? p->parentId : 0;
        }
    }
    e->parentId = newParentId;
    return true;
}

Entity* Scene::FindEntity(u32 id) {
    for (Entity& e : m_entities) {
        if (e.id == id) return &e;
    }
    return nullptr;
}

const Entity* Scene::FindEntity(u32 id) const {
    for (const Entity& e : m_entities) {
        if (e.id == id) return &e;
    }
    return nullptr;
}

Entity* Scene::GetSelectedEntity() {
    return (m_selectedEntityId == 0) ? nullptr : FindEntity(m_selectedEntityId);
}

const Entity* Scene::GetSelectedEntity() const {
    return (m_selectedEntityId == 0) ? nullptr : FindEntity(m_selectedEntityId);
}

Mat4 Scene::GetWorldMatrix(u32 entityId) const {
    const Entity* e = FindEntity(entityId);
    if (!e) return Mat4::Identity();

    Mat4 result = e->transform.GetModelMatrix();
    u32 parentId = e->parentId;
    i32 depth = 0;
    while (parentId != 0 && depth++ < 32) {
        const Entity* p = FindEntity(parentId);
        if (!p) break;
        result = p->transform.GetModelMatrix() * result;
        parentId = p->parentId;
    }
    return result;
}

bool Scene::IsEffectivelyVisible(u32 entityId) const {
    const Entity* e = FindEntity(entityId);
    if (!e || !e->visible) return false;
    u32 parentId = e->parentId;
    i32 depth = 0;
    while (parentId != 0 && depth++ < 32) {
        const Entity* p = FindEntity(parentId);
        if (!p) break;
        if (!p->visible) return false;
        parentId = p->parentId;
    }
    return true;
}

u32 Scene::PickEntity(const Ray& ray) const {
    u32 bestId = 0;
    f32 bestDist = 1e9f;

    for (const Entity& e : m_entities) {
        if (e.type == EntityType::Group || !IsEffectivelyVisible(e.id)) continue;

        const Mat4 world = GetWorldMatrix(e.id);
        const Vec3 center = world.GetTranslation();

        if (e.type == EntityType::Plane) {
            // Flat ground slab picking so floor doesn't hijack clicks on objects above it unless closer
            const f32 halfX = 6.0f * std::fabs(e.transform.scale.x);
            const f32 halfZ = 6.0f * std::fabs(e.transform.scale.z);
            f32 dist = 0.0f;
            if (IntersectRayAABB(ray,
                {center.x - halfX, center.y - 0.1f, center.z - halfZ},
                {center.x + halfX, center.y + 0.05f, center.z + halfZ},
                dist)) {
                if (dist + 0.15f < bestDist) {
                    bestDist = dist + 0.15f;
                    bestId = e.id;
                }
            }
            continue;
        }

        const f32 maxScale = std::max({
            std::fabs(e.transform.scale.x),
            std::fabs(e.transform.scale.y),
            std::fabs(e.transform.scale.z)
        });
        f32 radius = 0.9f * maxScale;
        if (e.type == EntityType::PointLight || e.type == EntityType::SpotLight || e.type == EntityType::DirectionalLight) {
            radius = 0.45f;
        }

        f32 dist = 0.0f;
        if (IntersectRaySphere(ray, center, radius, dist)) {
            if (dist < bestDist) {
                bestDist = dist;
                bestId = e.id;
            }
        }
    }

    return bestId;
}

void Scene::SavePlaySnapshot() {
    m_playSnapshot = m_entities;
}

void Scene::RestorePlaySnapshot() {
    if (!m_playSnapshot.empty()) {
        m_entities = m_playSnapshot;
        m_playSnapshot.clear();
    }
}

void Scene::ReplaceEntities(const std::vector<Entity>& entities, u32 selectedId, u32 nextId) {
    m_entities = entities;
    m_selectedEntityId = selectedId;
    m_nextEntityId = std::max(1u, nextId);
    for (const auto& e : m_entities) {
        if (e.id >= m_nextEntityId) {
            m_nextEntityId = e.id + 1;
        }
    }
}

} // namespace asta
