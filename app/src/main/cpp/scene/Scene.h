#pragma once

#include "core/Types.h"
#include "math/Mat4.h"
#include "math/Vec.h"
#include "scene/Entity.h"
#include <string>
#include <vector>

namespace asta {

class Scene {
public:
    Scene() = default;

    void BuildDefaultEditorScene();
    void BuildGraphicsValidationScene();
    void BuildStressTestScene(i32 targetMeshCount);
    void Clear();

    void Update(f32 deltaTime, bool isPlaying);

    // Entity management
    u32 CreateEntity(const std::string& name, EntityType type, u32 parentId = 0);
    bool DeleteEntity(u32 id);
    u32 DuplicateEntity(u32 id);
    bool ReparentEntity(u32 id, u32 newParentId);

    Entity* FindEntity(u32 id);
    const Entity* FindEntity(u32 id) const;
    const std::vector<Entity>& GetEntities() const { return m_entities; }

    void SetSelectedEntityId(u32 id) { m_selectedEntityId = id; }
    u32 GetSelectedEntityId() const { return m_selectedEntityId; }
    Entity* GetSelectedEntity();
    const Entity* GetSelectedEntity() const;

    Mat4 GetWorldMatrix(u32 entityId) const;
    bool IsEffectivelyVisible(u32 entityId) const;

    // Raycast selection against visible mesh/light entities
    u32 PickEntity(const Ray& ray) const;

    // Ambient lighting settings
    void SetAmbientColor(const Vec3& color) { m_ambientColor = color; }
    void SetAmbientIntensity(f32 intensity) { m_ambientIntensity = Clamp(intensity, 0.0f, 3.0f); }
    const Vec3& GetAmbientColor() const { return m_ambientColor; }
    f32 GetAmbientIntensity() const { return m_ambientIntensity; }

    // Play / Stop transform state snapshot
    void SavePlaySnapshot();
    void RestorePlaySnapshot();

    // Direct scene restoration helpers (used by Save/Load & Undo/Redo)
    void ReplaceEntities(const std::vector<Entity>& entities, u32 selectedId, u32 nextId);

private:
    std::vector<Entity> m_entities;
    std::vector<Entity> m_playSnapshot;
    u32 m_selectedEntityId = 0;
    u32 m_nextEntityId = 1;

    Vec3 m_ambientColor{0.58f, 0.68f, 0.84f};
    f32 m_ambientIntensity = 0.28f;
};

} // namespace asta
