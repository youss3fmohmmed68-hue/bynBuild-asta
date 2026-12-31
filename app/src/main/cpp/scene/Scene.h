#pragma once

#include "core/Types.h"
#include "math/Mat4.h"
#include "math/Vec.h"
#include "scene/Entity.h"
#include "world/SpatialGrid.h"
#include <string>
#include <unordered_map>
#include <vector>

namespace asta {

class AnimationSystem;

class Scene {
public:
    Scene() = default;

    void BuildDefaultEditorScene();
    void BuildGraphicsValidationScene();
    void BuildPhysicsValidationScene();
    void BuildVehicleValidationScene();
    void BuildAnimationValidationScene(AnimationSystem& animSys);
    void BuildStressTestScene(i32 targetMeshCount);
    void Clear();

    void Update(f32 deltaTime, bool isPlaying);

    // Entity management
    u32 CreateEntity(const std::string& name, EntityType type, u32 parentId = 0);
    u32 CreateVehicleActor(const std::string& name, u32 parentId = 0);
    u32 CreateSkinnedCharacterActor(const std::string& name, u32 parentId = 0);
    u32 CreatePlayableCharacterActor(const std::string& name, u32 parentId = 0);
    bool DeleteEntity(u32 id);
    u32 DuplicateEntity(u32 id);
    u32 DeleteSelectedEntities();
    u32 DuplicateSelectedEntities();
    bool ReparentEntity(u32 id, u32 newParentId);

    // Dynamic Component management
    bool AddComponent(u32 id, ComponentType comp);
    bool RemoveComponent(u32 id, ComponentType comp);

    Entity* FindEntity(u32 id);
    const Entity* FindEntity(u32 id) const;
    const std::vector<Entity>& GetEntities() const { return m_entities; }
    std::vector<Entity>& GetEntitiesMutable() { return m_entities; }

    void SetSelectedEntityId(u32 id, bool additive = false);
    void ToggleSelectEntity(u32 id);
    void ClearSelection();
    bool IsSelected(u32 id) const;
    const std::vector<u32>& GetSelectedIds() const { return m_selectedIds; }
    u32 GetSelectedEntityId() const { return m_selectedEntityId; }
    Entity* GetSelectedEntity();
    const Entity* GetSelectedEntity() const;

    Mat4 GetWorldMatrix(u32 entityId) const;
    bool IsEffectivelyVisible(u32 entityId) const;

    // ASTA 0.3 cached transform & visibility updates (returns number of entities updated)
    void MarkTransformDirty(u32 id);
    void MarkAllTransformsDirty();
    u32 UpdateWorldTransforms();
    u32 GetLastDirtyTransformUpdates() const { return m_lastDirtyUpdates; }

    // ASTA 0.4 spatial partitioning for large-scene raycast picking & queries
    void RebuildSpatialIndex();
    u32 GetSpatialCellCount() const { return m_spatialGrid.GetCellCount(); }

    // Raycast selection against visible mesh/light entities (accelerated via SpatialGrid)
    u32 PickEntity(const Ray& ray) const;

    // Ambient lighting settings
    void SetAmbientColor(const Vec3& color) { m_ambientColor = color; }
    void SetAmbientIntensity(f32 intensity) { m_ambientIntensity = Clamp(intensity, 0.0f, 3.0f); }
    const Vec3& GetAmbientColor() const { return m_ambientColor; }
    f32 GetAmbientIntensity() const { return m_ambientIntensity; }

    // Atmospheric Sky / Volumetric Clouds / Height Fog settings
    void ResetEnvironmentDefaults();
    void SetSkyAtmosphereSettings(const SkyAtmosphereSettings& s) { m_skySettings = s; }
    const SkyAtmosphereSettings& GetSkyAtmosphereSettings() const { return m_skySettings; }
    void SetVolumetricCloudSettings(const VolumetricCloudSettings& c) { m_cloudSettings = c; }
    const VolumetricCloudSettings& GetVolumetricCloudSettings() const { return m_cloudSettings; }
    void SetHeightFogSettings(const HeightFogSettings& f) { m_fogSettings = f; }
    const HeightFogSettings& GetHeightFogSettings() const { return m_fogSettings; }
    bool AllowFallbackEnvironment() const { return m_allowFallbackEnvironment; }

    // Play / Stop transform state snapshot
    void SavePlaySnapshot();
    void RestorePlaySnapshot();

    // Direct scene restoration helpers (used by Save/Load & Undo/Redo)
    void ReplaceEntities(const std::vector<Entity>& entities, u32 selectedId, u32 nextId);

private:
    void RebuildIndexMap();
    void SanitizeSelection();

    std::vector<Entity> m_entities;
    std::unordered_map<u32, size_t> m_idToIndex;
    std::vector<Entity> m_playSnapshot;
    SpatialGrid m_spatialGrid;
    u32 m_selectedEntityId = 0;
    std::vector<u32> m_selectedIds;
    u32 m_nextEntityId = 1;
    u32 m_lastDirtyUpdates = 0;
    bool m_hierarchyDirty = true;
    bool m_spatialDirty = true;

    Vec3 m_ambientColor{0.58f, 0.72f, 0.90f};
    f32 m_ambientIntensity = 0.42f;
    SkyAtmosphereSettings m_skySettings{};
    VolumetricCloudSettings m_cloudSettings{};
    HeightFogSettings m_fogSettings{};
    bool m_allowFallbackEnvironment = true;
};

} // namespace asta
