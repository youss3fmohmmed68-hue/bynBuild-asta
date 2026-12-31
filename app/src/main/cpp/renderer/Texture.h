#pragma once

#include "core/Types.h"
#include <GLES3/gl3.h>
#include <string>
#include <unordered_map>
#include <vector>

namespace asta {

// RAII OpenGL ES 3.0 2D Texture wrapper supporting RGBA8 image uploads and mipmaps.
class Texture {
public:
    Texture() = default;
    ~Texture();

    Texture(const Texture&) = delete;
    Texture& operator=(const Texture&) = delete;

    Texture(Texture&& other) noexcept;
    Texture& operator=(Texture&& other) noexcept;

    bool UploadRGBA(const u8* rgbaData, i32 width, i32 height, bool generateMipmaps = true, bool repeat = true);
    void Destroy();

    void Bind(u32 textureUnit) const;
    bool IsValid() const { return m_textureId != 0; }
    GLuint GetId() const { return m_textureId; }
    i32 GetWidth() const { return m_width; }
    i32 GetHeight() const { return m_height; }
    u64 GetGpuBytes() const { return m_gpuBytes; }

    static Texture CreateSolidRGBA(u8 r, u8 g, u8 b, u8 a);
    static Texture CreateCheckerboard(i32 size, i32 cells);
    static Texture CreateProceduralNormalMap(i32 size);

private:
    GLuint m_textureId = 0;
    i32 m_width = 0;
    i32 m_height = 0;
    u64 m_gpuBytes = 0;
};

struct TextureRecord {
    u32 id = 0;
    u64 contentHash = 0;
    std::string name;
    Texture texture;
    bool isNormalMap = false;
    bool persistent = false;
};

// Stores CPU metadata + GPU handles so textures survive context loss safely via pending buffers.
class TextureManager {
public:
    TextureManager() = default;

    void InitializeBuiltins();
    void ShutdownGpu();

    u32 RegisterTextureRGBA(const std::string& name, const u8* data, i32 width, i32 height, bool isNormalMap);
    bool RemoveTexture(u32 id);
    const Texture* GetTexture(u32 id) const;
    const Texture& GetDefaultWhite() const { return m_defaultWhite; }
    const Texture& GetDefaultNormal() const { return m_defaultNormal; }
    const Texture& GetChecker() const { return m_checker; }
    u32 GetValidationNormalId() const { return m_validationNormalId; }
    u32 GetActiveCount() const { return static_cast<u32>(m_records.size()); }
    u32 GetCacheHits() const { return m_cacheHits; }
    u64 GetTotalGpuBytes() const;

    const std::unordered_map<u32, TextureRecord>& GetRecords() const { return m_records; }

private:
    u32 m_nextId = 1;
    u32 m_validationNormalId = 0;
    u32 m_cacheHits = 0;
    Texture m_defaultWhite;
    Texture m_defaultNormal;
    Texture m_checker;
    std::unordered_map<u32, TextureRecord> m_records;
    std::unordered_map<u64, u32> m_hashToId;
};

} // namespace asta
