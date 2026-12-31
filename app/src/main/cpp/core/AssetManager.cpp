#include "AssetManager.h"

namespace asta {

namespace {
constexpr u64 kFnvPrime = 1099511628211ULL;
}

u64 AssetManager::HashBytes(const void* data, size_t size, u64 seed) {
    u64 hash = seed;
    const auto* bytes = static_cast<const unsigned char*>(data);
    if (bytes == nullptr || size == 0) {
        return hash;
    }
    for (size_t i = 0; i < size; ++i) {
        hash ^= static_cast<u64>(bytes[i]);
        hash *= kFnvPrime;
    }
    return hash;
}

u64 AssetManager::HashString(const std::string& str, u64 seed) {
    return HashBytes(str.data(), str.size(), seed);
}

void AssetManager::Clear() {
    m_meshes.clear();
    m_meshHashToId.clear();
    m_textures.clear();
    m_textureHashToId.clear();
    m_materials.clear();
    m_skeletons.clear();
    m_skeletonHashToId.clear();
    m_clips.clear();
    m_clipHashToId.clear();
    m_cacheHits = 0;
}

bool AssetManager::FindMeshByHash(u64 contentHash, u32& outId) {
    if (contentHash == 0) return false;
    auto it = m_meshHashToId.find(contentHash);
    if (it == m_meshHashToId.end()) return false;
    if (m_meshes.find(it->second) == m_meshes.end()) {
        m_meshHashToId.erase(it);
        return false;
    }
    outId = it->second;
    ++m_cacheHits;
    AcquireMesh(outId);
    return true;
}

void AssetManager::RegisterMesh(u32 id, const std::string& key, u64 contentHash,
                                u64 bytesEstimate, bool persistent) {
    AssetRecord rec;
    rec.id = id;
    rec.key = key;
    rec.contentHash = contentHash;
    rec.bytesEstimate = bytesEstimate;
    rec.refCount = persistent ? 1u : 0u;
    rec.persistent = persistent;
    m_meshes[id] = rec;
    if (contentHash != 0) {
        m_meshHashToId[contentHash] = id;
    }
}

void AssetManager::AcquireMesh(u32 id) {
    auto it = m_meshes.find(id);
    if (it != m_meshes.end()) {
        ++it->second.refCount;
    }
}

void AssetManager::ReleaseMesh(u32 id) {
    auto it = m_meshes.find(id);
    if (it != m_meshes.end() && it->second.refCount > 0) {
        --it->second.refCount;
    }
}

bool AssetManager::FindTextureByHash(u64 contentHash, u32& outId) {
    if (contentHash == 0) return false;
    auto it = m_textureHashToId.find(contentHash);
    if (it == m_textureHashToId.end()) return false;
    if (m_textures.find(it->second) == m_textures.end()) {
        m_textureHashToId.erase(it);
        return false;
    }
    outId = it->second;
    ++m_cacheHits;
    AcquireTexture(outId);
    return true;
}

void AssetManager::RegisterTexture(u32 id, const std::string& key, u64 contentHash,
                                   u64 bytesEstimate, bool persistent) {
    AssetRecord rec;
    rec.id = id;
    rec.key = key;
    rec.contentHash = contentHash;
    rec.bytesEstimate = bytesEstimate;
    rec.refCount = persistent ? 1u : 0u;
    rec.persistent = persistent;
    m_textures[id] = rec;
    if (contentHash != 0) {
        m_textureHashToId[contentHash] = id;
    }
}

void AssetManager::AcquireTexture(u32 id) {
    auto it = m_textures.find(id);
    if (it != m_textures.end()) {
        ++it->second.refCount;
    }
}

void AssetManager::ReleaseTexture(u32 id) {
    auto it = m_textures.find(id);
    if (it != m_textures.end() && it->second.refCount > 0) {
        --it->second.refCount;
    }
}

void AssetManager::RegisterMaterial(u32 id, const std::string& key, bool persistent) {
    AssetRecord rec;
    rec.id = id;
    rec.key = key;
    rec.refCount = persistent ? 1u : 0u;
    rec.persistent = persistent;
    m_materials[id] = rec;
}

void AssetManager::AcquireMaterial(u32 id) {
    auto it = m_materials.find(id);
    if (it != m_materials.end()) {
        ++it->second.refCount;
    }
}

void AssetManager::ReleaseMaterial(u32 id) {
    auto it = m_materials.find(id);
    if (it != m_materials.end() && it->second.refCount > 0) {
        --it->second.refCount;
    }
}

bool AssetManager::FindSkeletonByHash(u64 contentHash, u32& outId) {
    if (contentHash == 0) return false;
    auto it = m_skeletonHashToId.find(contentHash);
    if (it == m_skeletonHashToId.end()) return false;
    auto sIt = m_skeletons.find(it->second);
    if (sIt == m_skeletons.end()) {
        m_skeletonHashToId.erase(it);
        return false;
    }
    outId = it->second;
    ++m_cacheHits;
    ++sIt->second.refCount;
    return true;
}

void AssetManager::RegisterSkeleton(u32 id, const std::string& key, u64 contentHash,
                                    u64 bytesEstimate, bool persistent) {
    AssetRecord rec;
    rec.id = id;
    rec.key = key;
    rec.contentHash = contentHash;
    rec.bytesEstimate = bytesEstimate;
    rec.refCount = persistent ? 1u : 0u;
    rec.persistent = persistent;
    m_skeletons[id] = rec;
    if (contentHash != 0) {
        m_skeletonHashToId[contentHash] = id;
    }
}

bool AssetManager::FindClipByHash(u64 contentHash, u32& outId) {
    if (contentHash == 0) return false;
    auto it = m_clipHashToId.find(contentHash);
    if (it == m_clipHashToId.end()) return false;
    auto cIt = m_clips.find(it->second);
    if (cIt == m_clips.end()) {
        m_clipHashToId.erase(it);
        return false;
    }
    outId = it->second;
    ++m_cacheHits;
    ++cIt->second.refCount;
    return true;
}

void AssetManager::RegisterAnimationClip(u32 id, const std::string& key, u64 contentHash,
                                         u64 bytesEstimate, bool persistent) {
    AssetRecord rec;
    rec.id = id;
    rec.key = key;
    rec.contentHash = contentHash;
    rec.bytesEstimate = bytesEstimate;
    rec.refCount = persistent ? 1u : 0u;
    rec.persistent = persistent;
    m_clips[id] = rec;
    if (contentHash != 0) {
        m_clipHashToId[contentHash] = id;
    }
}

std::vector<u32> AssetManager::CollectUnusedMeshes(const std::unordered_set<u32>& activeMeshIds) {
    std::vector<u32> toRemove;
    for (auto it = m_meshes.begin(); it != m_meshes.end(); ) {
        const u32 id = it->first;
        const bool isActive = activeMeshIds.find(id) != activeMeshIds.end();
        it->second.refCount = isActive ? 1u : 0u;
        if (!it->second.persistent && !isActive) {
            toRemove.push_back(id);
            if (it->second.contentHash != 0) {
                auto hIt = m_meshHashToId.find(it->second.contentHash);
                if (hIt != m_meshHashToId.end() && hIt->second == id) {
                    m_meshHashToId.erase(hIt);
                }
            }
            it = m_meshes.erase(it);
        } else {
            ++it;
        }
    }
    return toRemove;
}

std::vector<u32> AssetManager::CollectUnusedTextures(const std::unordered_set<u32>& activeTextureIds) {
    std::vector<u32> toRemove;
    for (auto it = m_textures.begin(); it != m_textures.end(); ) {
        const u32 id = it->first;
        const bool isActive = activeTextureIds.find(id) != activeTextureIds.end();
        it->second.refCount = isActive ? 1u : 0u;
        if (!it->second.persistent && !isActive) {
            toRemove.push_back(id);
            if (it->second.contentHash != 0) {
                auto hIt = m_textureHashToId.find(it->second.contentHash);
                if (hIt != m_textureHashToId.end() && hIt->second == id) {
                    m_textureHashToId.erase(hIt);
                }
            }
            it = m_textures.erase(it);
        } else {
            ++it;
        }
    }
    return toRemove;
}

void AssetManager::SyncMaterialRefCounts(const std::unordered_map<u32, u32>& materialUsageCounts) {
    for (auto& kv : m_materials) {
        auto uIt = materialUsageCounts.find(kv.first);
        kv.second.refCount = (uIt != materialUsageCounts.end()) ? uIt->second : 0u;
    }
}

u32 AssetManager::GetMeshRefCount(u32 id) const {
    auto it = m_meshes.find(id);
    return (it != m_meshes.end()) ? it->second.refCount : 0u;
}

u32 AssetManager::GetTextureRefCount(u32 id) const {
    auto it = m_textures.find(id);
    return (it != m_textures.end()) ? it->second.refCount : 0u;
}

u32 AssetManager::GetMaterialRefCount(u32 id) const {
    auto it = m_materials.find(id);
    return (it != m_materials.end()) ? it->second.refCount : 0u;
}

} // namespace asta
