#pragma once

#include <algorithm>
#include <atomic>
#include "Types.h"

namespace asta {

struct GpuMemorySnapshot {
    u64 meshBufferBytes = 0;
    u64 instanceBufferBytes = 0;
    u64 textureBytes = 0;
    u64 shadowMapBytes = 0;
    u64 totalBytes = 0;
    u64 peakBytes = 0;
    u32 liveGlObjects = 0;
};

class GpuMemoryTracker {
public:
    void AddMeshBuffer(u64 bytes, u32 objectCount = 0) {
        if (bytes > 0) {
            m_meshBufferBytes.fetch_add(bytes, std::memory_order_relaxed);
            UpdatePeak();
        }
        if (objectCount > 0) {
            m_liveGlObjects.fetch_add(objectCount, std::memory_order_relaxed);
        }
    }

    void RemoveMeshBuffer(u64 bytes, u32 objectCount = 0) {
        SubClamp(m_meshBufferBytes, bytes);
        SubClamp(m_liveGlObjects, objectCount);
    }

    void AddInstanceBuffer(u64 bytes, u32 objectCount = 0) {
        if (bytes > 0) {
            m_instanceBufferBytes.fetch_add(bytes, std::memory_order_relaxed);
            UpdatePeak();
        }
        if (objectCount > 0) {
            m_liveGlObjects.fetch_add(objectCount, std::memory_order_relaxed);
        }
    }

    void RemoveInstanceBuffer(u64 bytes, u32 objectCount = 0) {
        SubClamp(m_instanceBufferBytes, bytes);
        SubClamp(m_liveGlObjects, objectCount);
    }

    void AddTexture(u64 bytes, u32 objectCount = 1) {
        if (bytes > 0) {
            m_textureBytes.fetch_add(bytes, std::memory_order_relaxed);
            UpdatePeak();
        }
        if (objectCount > 0) {
            m_liveGlObjects.fetch_add(objectCount, std::memory_order_relaxed);
        }
    }

    void RemoveTexture(u64 bytes, u32 objectCount = 1) {
        SubClamp(m_textureBytes, bytes);
        SubClamp(m_liveGlObjects, objectCount);
    }

    void SetShadowMap(u64 bytes, u32 objectCount) {
        m_shadowMapBytes.store(bytes, std::memory_order_relaxed);
        u32 prev = m_shadowMapObjects.exchange(objectCount, std::memory_order_relaxed);
        if (objectCount >= prev) {
            m_liveGlObjects.fetch_add(objectCount - prev, std::memory_order_relaxed);
        } else {
            SubClamp(m_liveGlObjects, prev - objectCount);
        }
        UpdatePeak();
    }

    void Reset() {
        m_meshBufferBytes.store(0, std::memory_order_relaxed);
        m_instanceBufferBytes.store(0, std::memory_order_relaxed);
        m_textureBytes.store(0, std::memory_order_relaxed);
        m_shadowMapBytes.store(0, std::memory_order_relaxed);
        m_shadowMapObjects.store(0, std::memory_order_relaxed);
        m_liveGlObjects.store(0, std::memory_order_relaxed);
        // Preserve peak across soft resets only if desired? Reset peak on full context shutdown.
        m_peakBytes.store(0, std::memory_order_relaxed);
    }

    GpuMemorySnapshot GetSnapshot() const {
        GpuMemorySnapshot snap;
        snap.meshBufferBytes = m_meshBufferBytes.load(std::memory_order_relaxed);
        snap.instanceBufferBytes = m_instanceBufferBytes.load(std::memory_order_relaxed);
        snap.textureBytes = m_textureBytes.load(std::memory_order_relaxed);
        snap.shadowMapBytes = m_shadowMapBytes.load(std::memory_order_relaxed);
        snap.totalBytes = snap.meshBufferBytes + snap.instanceBufferBytes +
                          snap.textureBytes + snap.shadowMapBytes;
        snap.peakBytes = std::max(m_peakBytes.load(std::memory_order_relaxed), snap.totalBytes);
        snap.liveGlObjects = m_liveGlObjects.load(std::memory_order_relaxed);
        return snap;
    }

    u64 GetTotalBytes() const {
        return m_meshBufferBytes.load(std::memory_order_relaxed) +
               m_instanceBufferBytes.load(std::memory_order_relaxed) +
               m_textureBytes.load(std::memory_order_relaxed) +
               m_shadowMapBytes.load(std::memory_order_relaxed);
    }

private:
    static void SubClamp(std::atomic<u64>& target, u64 delta) {
        if (delta == 0) return;
        u64 cur = target.load(std::memory_order_relaxed);
        while (true) {
            u64 next = (cur > delta) ? (cur - delta) : 0;
            if (target.compare_exchange_weak(cur, next, std::memory_order_relaxed)) {
                break;
            }
        }
    }

    static void SubClamp(std::atomic<u32>& target, u32 delta) {
        if (delta == 0) return;
        u32 cur = target.load(std::memory_order_relaxed);
        while (true) {
            u32 next = (cur > delta) ? (cur - delta) : 0;
            if (target.compare_exchange_weak(cur, next, std::memory_order_relaxed)) {
                break;
            }
        }
    }

    void UpdatePeak() {
        const u64 total = GetTotalBytes();
        u64 prev = m_peakBytes.load(std::memory_order_relaxed);
        while (total > prev &&
               !m_peakBytes.compare_exchange_weak(prev, total, std::memory_order_relaxed)) {
        }
    }

    std::atomic<u64> m_meshBufferBytes{0};
    std::atomic<u64> m_instanceBufferBytes{0};
    std::atomic<u64> m_textureBytes{0};
    std::atomic<u64> m_shadowMapBytes{0};
    std::atomic<u64> m_peakBytes{0};
    std::atomic<u32> m_shadowMapObjects{0};
    std::atomic<u32> m_liveGlObjects{0};
};

} // namespace asta
