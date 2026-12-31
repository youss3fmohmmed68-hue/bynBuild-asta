#pragma once

#include <algorithm>
#include <cstddef>
#include <unordered_map>
#include <vector>
#include "../core/Types.h"
#include "../math/Mat4.h"

namespace asta {

class Mesh;

struct BatchKey {
    const Mesh* mesh = nullptr;
    u32 materialId = 0;
    u32 skinEntityId = 0; // Non-zero for skinned meshes so each character uses its own bone palette.
    bool receiveShadows = true;
    bool isTransparent = false;

    bool operator==(const BatchKey& other) const {
        return mesh == other.mesh &&
               materialId == other.materialId &&
               skinEntityId == other.skinEntityId &&
               receiveShadows == other.receiveShadows &&
               isTransparent == other.isTransparent;
    }
};

struct BatchKeyHasher {
    size_t operator()(const BatchKey& k) const {
        size_t h = reinterpret_cast<size_t>(k.mesh);
        h ^= static_cast<size_t>(k.materialId) * 2654435761u + 0x9e3779b9u + (h << 6) + (h >> 2);
        h ^= static_cast<size_t>(k.skinEntityId) * 2246822519u;
        h ^= (k.receiveShadows ? 0x101u : 0x202u) + (k.isTransparent ? 0x404u : 0x808u);
        return h;
    }
};

struct RenderInstanceItem {
    Mat4 model = Mat4::Identity();
    f32 isSelected = 0.0f;
    f32 distSqToCamera = 0.0f;
    u32 entityId = 0;
};

struct RenderBatch {
    BatchKey key;
    std::vector<RenderInstanceItem> items;
};

class RenderBatcher {
public:
    void Clear() {
        m_opaqueBatches.clear();
        m_opaqueLookup.clear();
        m_transparentItems.clear();
        m_transparentBatches.clear();
    }

    void Reserve(size_t estimatedEntities) {
        m_opaqueLookup.reserve(estimatedEntities / 4 + 8);
        m_transparentItems.reserve(16);
    }

    void Submit(const BatchKey& key, const RenderInstanceItem& item) {
        if (key.mesh == nullptr) return;

        if (key.isTransparent) {
            TransparentEntry entry;
            entry.key = key;
            entry.item = item;
            m_transparentItems.push_back(entry);
            return;
        }

        auto it = m_opaqueLookup.find(key);
        if (it == m_opaqueLookup.end()) {
            const size_t idx = m_opaqueBatches.size();
            m_opaqueLookup.emplace(key, idx);
            RenderBatch batch;
            batch.key = key;
            batch.items.reserve(16);
            batch.items.push_back(item);
            m_opaqueBatches.push_back(std::move(batch));
        } else {
            m_opaqueBatches[it->second].items.push_back(item);
        }
    }

    // Sorts opaque batches by materialId (then mesh pointer) to minimize state switches,
    // and builds back-to-front transparent batches preserving exact painter ordering.
    void Finalize() {
        std::sort(m_opaqueBatches.begin(), m_opaqueBatches.end(),
                  [](const RenderBatch& a, const RenderBatch& b) {
                      if (a.key.materialId != b.key.materialId) {
                          return a.key.materialId < b.key.materialId;
                      }
                      if (a.key.mesh != b.key.mesh) {
                          return a.key.mesh < b.key.mesh;
                      }
                      if (a.key.skinEntityId != b.key.skinEntityId) {
                          return a.key.skinEntityId < b.key.skinEntityId;
                      }
                      return a.key.receiveShadows < b.key.receiveShadows;
                  });

        m_transparentBatches.clear();
        if (!m_transparentItems.empty()) {
            std::sort(m_transparentItems.begin(), m_transparentItems.end(),
                      [](const TransparentEntry& a, const TransparentEntry& b) {
                          return a.item.distSqToCamera > b.item.distSqToCamera;
                      });

            // Group only adjacent entries with matching BatchKey so back-to-front order is never violated.
            for (const auto& entry : m_transparentItems) {
                if (!m_transparentBatches.empty() &&
                    m_transparentBatches.back().key == entry.key) {
                    m_transparentBatches.back().items.push_back(entry.item);
                } else {
                    RenderBatch batch;
                    batch.key = entry.key;
                    batch.items.push_back(entry.item);
                    m_transparentBatches.push_back(std::move(batch));
                }
            }
        }
    }

    const std::vector<RenderBatch>& GetOpaqueBatches() const { return m_opaqueBatches; }
    const std::vector<RenderBatch>& GetTransparentBatches() const { return m_transparentBatches; }

    u32 GetTotalBatchCount() const {
        return static_cast<u32>(m_opaqueBatches.size() + m_transparentBatches.size());
    }

    // Reusable scratch arrays for instanced uploads (zero per-frame heap churn).
    void PackBatch(const RenderBatch& batch,
                   std::vector<Mat4>& outModels,
                   std::vector<f32>& outSelected) const {
        const size_t n = batch.items.size();
        outModels.resize(n);
        outSelected.resize(n);
        for (size_t i = 0; i < n; ++i) {
            outModels[i] = batch.items[i].model;
            outSelected[i] = batch.items[i].isSelected;
        }
    }

private:
    struct TransparentEntry {
        BatchKey key;
        RenderInstanceItem item;
    };

    std::vector<RenderBatch> m_opaqueBatches;
    std::unordered_map<BatchKey, size_t, BatchKeyHasher> m_opaqueLookup;
    std::vector<TransparentEntry> m_transparentItems;
    std::vector<RenderBatch> m_transparentBatches;
};

} // namespace asta
