#pragma once

#include <cstddef>
#include <string>
#include <unordered_map>
#include <unordered_set>
#include <vector>
#include "Types.h"

namespace asta {

struct AssetRecord {
    u32 id = 0;
    u64 contentHash = 0;
    u32 refCount = 0;
    u64 bytesEstimate = 0;
    bool persistent = false; // Built-in/default engine assets are never evicted.
    std::string key;
};

class AssetManager {
public:
    static u64 HashBytes(const void* data, size_t size, u64 seed = 14695981039346656037ULL);
    static u64 HashString(const std::string& str, u64 seed = 14695981039346656037ULL);

    void Clear();

    // Mesh deduplication & ref-counting
    bool FindMeshByHash(u64 contentHash, u32& outId);
    void RegisterMesh(u32 id, const std::string& key, u64 contentHash, u64 bytesEstimate, bool persistent);
    void AcquireMesh(u32 id);
    void ReleaseMesh(u32 id);

    // Texture deduplication & ref-counting
    bool FindTextureByHash(u64 contentHash, u32& outId);
    void RegisterTexture(u32 id, const std::string& key, u64 contentHash, u64 bytesEstimate, bool persistent);
    void AcquireTexture(u32 id);
    void ReleaseTexture(u32 id);

    // Material ref-counting
    void RegisterMaterial(u32 id, const std::string& key, bool persistent);
    void AcquireMaterial(u32 id);
    void ReleaseMaterial(u32 id);

    // Skeleton deduplication & ref-counting (ASTA 0.6)
    bool FindSkeletonByHash(u64 contentHash, u32& outId);
    void RegisterSkeleton(u32 id, const std::string& key, u64 contentHash, u64 bytesEstimate, bool persistent);

    // Animation Clip deduplication & ref-counting (ASTA 0.6)
    bool FindClipByHash(u64 contentHash, u32& outId);
    void RegisterAnimationClip(u32 id, const std::string& key, u64 contentHash, u64 bytesEstimate, bool persistent);

    // Sync live scene references and collect unreferenced non-persistent asset IDs to free.
    std::vector<u32> CollectUnusedMeshes(const std::unordered_set<u32>& activeMeshIds);
    std::vector<u32> CollectUnusedTextures(const std::unordered_set<u32>& activeTextureIds);
    void SyncMaterialRefCounts(const std::unordered_map<u32, u32>& materialUsageCounts);

    u32 GetCacheHits() const { return m_cacheHits; }
    void IncrementCacheHits() { ++m_cacheHits; }

    size_t GetTrackedMeshCount() const { return m_meshes.size(); }
    size_t GetTrackedTextureCount() const { return m_textures.size(); }
    size_t GetTrackedMaterialCount() const { return m_materials.size(); }
    size_t GetTrackedSkeletonCount() const { return m_skeletons.size(); }
    size_t GetTrackedClipCount() const { return m_clips.size(); }

    u32 GetMeshRefCount(u32 id) const;
    u32 GetTextureRefCount(u32 id) const;
    u32 GetMaterialRefCount(u32 id) const;

private:
    std::unordered_map<u32, AssetRecord> m_meshes;
    std::unordered_map<u64, u32> m_meshHashToId;

    std::unordered_map<u32, AssetRecord> m_textures;
    std::unordered_map<u64, u32> m_textureHashToId;

    std::unordered_map<u32, AssetRecord> m_materials;

    std::unordered_map<u32, AssetRecord> m_skeletons;
    std::unordered_map<u64, u32> m_skeletonHashToId;

    std::unordered_map<u32, AssetRecord> m_clips;
    std::unordered_map<u64, u32> m_clipHashToId;

    u32 m_cacheHits = 0;
};

} // namespace asta
