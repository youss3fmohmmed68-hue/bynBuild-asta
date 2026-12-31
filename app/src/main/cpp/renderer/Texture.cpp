#include "renderer/Texture.h"
#include "core/AssetManager.h"
#include "core/Log.h"
#include <EGL/egl.h>
#include <cmath>
#include <vector>

namespace asta {

Texture::~Texture() {
    Destroy();
}

Texture::Texture(Texture&& other) noexcept
    : m_textureId(other.m_textureId),
      m_width(other.m_width),
      m_height(other.m_height),
      m_gpuBytes(other.m_gpuBytes) {
    other.m_textureId = 0;
    other.m_width = 0;
    other.m_height = 0;
    other.m_gpuBytes = 0;
}

Texture& Texture::operator=(Texture&& other) noexcept {
    if (this != &other) {
        Destroy();
        m_textureId = other.m_textureId;
        m_width = other.m_width;
        m_height = other.m_height;
        m_gpuBytes = other.m_gpuBytes;
        other.m_textureId = 0;
        other.m_width = 0;
        other.m_height = 0;
        other.m_gpuBytes = 0;
    }
    return *this;
}

bool Texture::UploadRGBA(const u8* rgbaData, i32 width, i32 height, bool generateMipmaps, bool repeat) {
    Destroy();
    if (!rgbaData || width <= 0 || height <= 0 || eglGetCurrentContext() == EGL_NO_CONTEXT) {
        return false;
    }

    glGenTextures(1, &m_textureId);
    if (m_textureId == 0) {
        ASTA_LOGE("Failed to allocate OpenGL texture handle.");
        return false;
    }

    glBindTexture(GL_TEXTURE_2D, m_textureId);
    glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
    glTexImage2D(
        GL_TEXTURE_2D,
        0,
        GL_RGBA8,
        width,
        height,
        0,
        GL_RGBA,
        GL_UNSIGNED_BYTE,
        rgbaData
    );

    const GLint wrap = repeat ? GL_REPEAT : GL_CLAMP_TO_EDGE;
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, wrap);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, wrap);

    if (generateMipmaps && width > 1 && height > 1) {
        glGenerateMipmap(GL_TEXTURE_2D);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
    } else {
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    }
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glBindTexture(GL_TEXTURE_2D, 0);

    m_width = width;
    m_height = height;
    const u64 baseBytes = static_cast<u64>(width) * static_cast<u64>(height) * 4ULL;
    m_gpuBytes = (generateMipmaps && width > 1 && height > 1) ? ((baseBytes * 4ULL) / 3ULL) : baseBytes;
    return true;
}

void Texture::Destroy() {
    if (m_textureId != 0) {
        if (eglGetCurrentContext() != EGL_NO_CONTEXT) {
            glDeleteTextures(1, &m_textureId);
        }
        m_textureId = 0;
    }
    m_width = 0;
    m_height = 0;
    m_gpuBytes = 0;
}

void Texture::Bind(u32 textureUnit) const {
    glActiveTexture(GL_TEXTURE0 + textureUnit);
    glBindTexture(GL_TEXTURE_2D, m_textureId);
}

Texture Texture::CreateSolidRGBA(u8 r, u8 g, u8 b, u8 a) {
    const u8 pixel[4] = {r, g, b, a};
    Texture tex;
    tex.UploadRGBA(pixel, 1, 1, false, true);
    return tex;
}

Texture Texture::CreateCheckerboard(i32 size, i32 cells) {
    std::vector<u8> pixels(static_cast<size_t>(size * size * 4), 255);
    const i32 cellSize = (size / cells > 0) ? (size / cells) : 1;

    for (i32 y = 0; y < size; ++y) {
        for (i32 x = 0; x < size; ++x) {
            const bool isLight = (((x / cellSize) + (y / cellSize)) % 2) == 0;
            const bool isBorder = (x % cellSize == 0) || (y % cellSize == 0);
            const size_t idx = static_cast<size_t>((y * size + x) * 4);
            if (isBorder) {
                pixels[idx + 0] = 166;
                pixels[idx + 1] = 160;
                pixels[idx + 2] = 152;
            } else if (isLight) {
                pixels[idx + 0] = 218;
                pixels[idx + 1] = 212;
                pixels[idx + 2] = 204;
            } else {
                pixels[idx + 0] = 184;
                pixels[idx + 1] = 178;
                pixels[idx + 2] = 170;
            }
            pixels[idx + 3] = 255;
        }
    }

    Texture tex;
    tex.UploadRGBA(pixels.data(), size, size, true, true);
    return tex;
}

Texture Texture::CreateProceduralNormalMap(i32 size) {
    const i32 dim = (size >= 32) ? size : 128;
    std::vector<u8> pixels(static_cast<size_t>(dim * dim * 4), 255);
    const i32 tile = dim / 4;
    const i32 bevel = (tile / 6 > 2) ? (tile / 6) : 2;

    for (i32 y = 0; y < dim; ++y) {
        const i32 row = y / tile;
        const i32 offset = (row % 2 == 0) ? 0 : (tile / 2);
        const i32 ly = y % tile;
        for (i32 x = 0; x < dim; ++x) {
            const i32 lx = (x + offset) % tile;
            f32 nx = 0.0f;
            f32 ny = 0.0f;
            if (lx < bevel) nx = -0.75f;
            else if (lx >= tile - bevel) nx = 0.75f;
            if (ly < bevel) ny = -0.75f;
            else if (ly >= tile - bevel) ny = 0.75f;
            const f32 nz = 1.0f;
            const f32 invLen = 1.0f / std::sqrt(nx * nx + ny * ny + nz * nz);
            const size_t idx = static_cast<size_t>((y * dim + x) * 4);
            pixels[idx + 0] = static_cast<u8>((nx * invLen * 0.5f + 0.5f) * 255.0f);
            pixels[idx + 1] = static_cast<u8>((ny * invLen * 0.5f + 0.5f) * 255.0f);
            pixels[idx + 2] = static_cast<u8>((nz * invLen * 0.5f + 0.5f) * 255.0f);
            pixels[idx + 3] = 255;
        }
    }

    Texture tex;
    tex.UploadRGBA(pixels.data(), dim, dim, true, true);
    return tex;
}

void TextureManager::InitializeBuiltins() {
    m_defaultWhite = Texture::CreateSolidRGBA(255, 255, 255, 255);
    m_defaultNormal = Texture::CreateSolidRGBA(128, 128, 255, 255);
    m_checker = Texture::CreateCheckerboard(256, 8);

    Texture normalTex = Texture::CreateProceduralNormalMap(128);
    if (normalTex.IsValid()) {
        const u32 id = m_nextId++;
        TextureRecord rec{};
        rec.id = id;
        rec.contentHash = 0;
        rec.name = "T_ValidationBrick_N";
        rec.texture = std::move(normalTex);
        rec.isNormalMap = true;
        rec.persistent = true;
        m_records.emplace(id, std::move(rec));
        m_validationNormalId = id;
    }
}

void TextureManager::ShutdownGpu() {
    m_defaultWhite.Destroy();
    m_defaultNormal.Destroy();
    m_checker.Destroy();
    for (auto& pair : m_records) {
        pair.second.texture.Destroy();
    }
    m_records.clear();
    m_hashToId.clear();
    m_validationNormalId = 0;
    m_cacheHits = 0;
}

u32 TextureManager::RegisterTextureRGBA(
    const std::string& name, const u8* data, i32 width, i32 height, bool isNormalMap
) {
    if (!data || width <= 0 || height <= 0) {
        return 0;
    }

    // Content-hash deduplication avoids uploading identical textures multiple times.
    const size_t pixelBytes = static_cast<size_t>(width) * static_cast<size_t>(height) * 4u;
    u64 hash = AssetManager::HashBytes(data, pixelBytes);
    hash = AssetManager::HashBytes(&width, sizeof(width), hash);
    hash = AssetManager::HashBytes(&height, sizeof(height), hash);
    const u8 normFlag = isNormalMap ? 1u : 0u;
    hash = AssetManager::HashBytes(&normFlag, sizeof(normFlag), hash);

    const auto existing = m_hashToId.find(hash);
    if (existing != m_hashToId.end() && m_records.find(existing->second) != m_records.end()) {
        ++m_cacheHits;
        ASTA_LOGI("Reused cached texture '%s' (id=%u, cacheHits=%u)", name.c_str(), existing->second, m_cacheHits);
        return existing->second;
    }

    Texture tex;
    if (!tex.UploadRGBA(data, width, height, true, true)) {
        return 0;
    }
    const u32 id = m_nextId++;
    TextureRecord record{};
    record.id = id;
    record.contentHash = hash;
    record.name = name;
    record.texture = std::move(tex);
    record.isNormalMap = isNormalMap;
    record.persistent = false;
    m_records.emplace(id, std::move(record));
    m_hashToId[hash] = id;
    ASTA_LOGI("Uploaded texture '%s' (id=%u, %dx%d, normal=%d)", name.c_str(), id, width, height, isNormalMap ? 1 : 0);
    return id;
}

bool TextureManager::RemoveTexture(u32 id) {
    auto it = m_records.find(id);
    if (it == m_records.end() || it->second.persistent) {
        return false;
    }
    if (it->second.contentHash != 0) {
        auto hIt = m_hashToId.find(it->second.contentHash);
        if (hIt != m_hashToId.end() && hIt->second == id) {
            m_hashToId.erase(hIt);
        }
    }
    it->second.texture.Destroy();
    m_records.erase(it);
    return true;
}

u64 TextureManager::GetTotalGpuBytes() const {
    u64 bytes = m_defaultWhite.GetGpuBytes() +
                m_defaultNormal.GetGpuBytes() +
                m_checker.GetGpuBytes();
    for (const auto& pair : m_records) {
        bytes += pair.second.texture.GetGpuBytes();
    }
    return bytes;
}

const Texture* TextureManager::GetTexture(u32 id) const {
    const auto it = m_records.find(id);
    if (it == m_records.end() || !it->second.texture.IsValid()) {
        return nullptr;
    }
    return &it->second.texture;
}

} // namespace asta
