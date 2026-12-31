#include "renderer/Mesh.h"
#include "core/GpuMemoryTracker.h"
#include "core/Log.h"
#include <EGL/egl.h>
#include <algorithm>
#include <cmath>
#include <cstddef>
#include <sstream>

namespace asta {

struct InstanceAttribData {
    f32 model[16];
    f32 isSelected;
};

// ======================== Mesh ========================

Mesh::~Mesh() {
    Destroy();
}

Mesh::Mesh(Mesh&& other) noexcept
    : m_vao(other.m_vao),
      m_vbo(other.m_vbo),
      m_ebo(other.m_ebo),
      m_wireVao(other.m_wireVao),
      m_wireEbo(other.m_wireEbo),
      m_instanceVbo(other.m_instanceVbo),
      m_instanceCapacityBytes(other.m_instanceCapacityBytes),
      m_instanceMemOwner(other.m_instanceMemOwner),
      m_gpuBytes(other.m_gpuBytes),
      m_indexCount(other.m_indexCount),
      m_wireIndexCount(other.m_wireIndexCount),
      m_boundsMin(other.m_boundsMin),
      m_boundsMax(other.m_boundsMax),
      m_boundingRadius(other.m_boundingRadius) {
    other.m_vao = 0;
    other.m_vbo = 0;
    other.m_ebo = 0;
    other.m_wireVao = 0;
    other.m_wireEbo = 0;
    other.m_instanceVbo = 0;
    other.m_instanceCapacityBytes = 0;
    other.m_instanceMemOwner = nullptr;
    other.m_gpuBytes = 0;
    other.m_indexCount = 0;
    other.m_wireIndexCount = 0;
}

Mesh& Mesh::operator=(Mesh&& other) noexcept {
    if (this != &other) {
        Destroy();
        m_vao = other.m_vao;
        m_vbo = other.m_vbo;
        m_ebo = other.m_ebo;
        m_wireVao = other.m_wireVao;
        m_wireEbo = other.m_wireEbo;
        m_instanceVbo = other.m_instanceVbo;
        m_instanceCapacityBytes = other.m_instanceCapacityBytes;
        m_instanceMemOwner = other.m_instanceMemOwner;
        m_gpuBytes = other.m_gpuBytes;
        m_indexCount = other.m_indexCount;
        m_wireIndexCount = other.m_wireIndexCount;
        m_boundsMin = other.m_boundsMin;
        m_boundsMax = other.m_boundsMax;
        m_boundingRadius = other.m_boundingRadius;
        other.m_vao = 0;
        other.m_vbo = 0;
        other.m_ebo = 0;
        other.m_wireVao = 0;
        other.m_wireEbo = 0;
        other.m_instanceVbo = 0;
        other.m_instanceCapacityBytes = 0;
        other.m_instanceMemOwner = nullptr;
        other.m_gpuBytes = 0;
        other.m_indexCount = 0;
        other.m_wireIndexCount = 0;
    }
    return *this;
}

static void ConfigureVertexAttribs() {
    constexpr GLsizei kStride = static_cast<GLsizei>(sizeof(Vertex));
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, kStride,
                          reinterpret_cast<const void*>(offsetof(Vertex, position)));
    glEnableVertexAttribArray(1);
    glVertexAttribPointer(1, 3, GL_FLOAT, GL_FALSE, kStride,
                          reinterpret_cast<const void*>(offsetof(Vertex, normal)));
    glEnableVertexAttribArray(2);
    glVertexAttribPointer(2, 3, GL_FLOAT, GL_FALSE, kStride,
                          reinterpret_cast<const void*>(offsetof(Vertex, color)));
    glEnableVertexAttribArray(3);
    glVertexAttribPointer(3, 2, GL_FLOAT, GL_FALSE, kStride,
                          reinterpret_cast<const void*>(offsetof(Vertex, uv)));
    glEnableVertexAttribArray(4);
    // Locations 4..8 are reserved for per-instance transforms; disable by default on VAO.
    glDisableVertexAttribArray(4);
    glEnableVertexAttribArray(9);
    glVertexAttribPointer(9, 4, GL_FLOAT, GL_FALSE, kStride,
                          reinterpret_cast<const void*>(offsetof(Vertex, boneIndices)));
    glEnableVertexAttribArray(10);
    glVertexAttribPointer(10, 4, GL_FLOAT, GL_FALSE, kStride,
                          reinterpret_cast<const void*>(offsetof(Vertex, boneWeights)));
}

void Mesh::ComputeBounds(const std::vector<Vertex>& vertices) {
    if (vertices.empty()) return;
    Vec3 bMin = vertices[0].position;
    Vec3 bMax = vertices[0].position;
    f32 maxRadSq = 0.0f;
    for (const auto& v : vertices) {
        bMin.x = std::min(bMin.x, v.position.x);
        bMin.y = std::min(bMin.y, v.position.y);
        bMin.z = std::min(bMin.z, v.position.z);
        bMax.x = std::max(bMax.x, v.position.x);
        bMax.y = std::max(bMax.y, v.position.y);
        bMax.z = std::max(bMax.z, v.position.z);
        maxRadSq = std::max(maxRadSq, v.position.LengthSq());
    }
    m_boundsMin = bMin;
    m_boundsMax = bMax;
    m_boundingRadius = std::sqrt(maxRadSq);
}

static std::vector<u16> BuildTriangleWireIndices(const std::vector<u16>& triIndices) {
    std::vector<u16> wire;
    wire.reserve(triIndices.size() * 2);
    for (size_t i = 0; i + 2 < triIndices.size(); i += 3) {
        const u16 a = triIndices[i];
        const u16 b = triIndices[i + 1];
        const u16 c = triIndices[i + 2];
        wire.push_back(a); wire.push_back(b);
        wire.push_back(b); wire.push_back(c);
        wire.push_back(c); wire.push_back(a);
    }
    return wire;
}

bool Mesh::Upload(
    const std::vector<Vertex>& vertices,
    const std::vector<u16>& triangleIndices,
    const std::vector<u16>& wireframeIndices
) {
    Destroy();
    if (eglGetCurrentContext() == EGL_NO_CONTEXT) {
        ASTA_LOGE("Mesh::Upload rejected: no current EGL context.");
        return false;
    }
    if (vertices.empty() || triangleIndices.empty()) {
        ASTA_LOGE("Mesh::Upload rejected empty geometry buffers.");
        return false;
    }

    ComputeBounds(vertices);

    glGenVertexArrays(1, &m_vao);
    glGenBuffers(1, &m_vbo);
    glGenBuffers(1, &m_ebo);

    glBindVertexArray(m_vao);

    glBindBuffer(GL_ARRAY_BUFFER, m_vbo);
    glBufferData(
        GL_ARRAY_BUFFER,
        static_cast<GLsizeiptr>(vertices.size() * sizeof(Vertex)),
        vertices.data(),
        GL_STATIC_DRAW
    );

    glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, m_ebo);
    glBufferData(
        GL_ELEMENT_ARRAY_BUFFER,
        static_cast<GLsizeiptr>(triangleIndices.size() * sizeof(u16)),
        triangleIndices.data(),
        GL_STATIC_DRAW
    );

    ConfigureVertexAttribs();
    glBindVertexArray(0);
    m_indexCount = static_cast<u32>(triangleIndices.size());

    const std::vector<u16> resolvedWire = wireframeIndices.empty()
        ? BuildTriangleWireIndices(triangleIndices)
        : wireframeIndices;

    if (!resolvedWire.empty()) {
        glGenVertexArrays(1, &m_wireVao);
        glGenBuffers(1, &m_wireEbo);

        glBindVertexArray(m_wireVao);
        glBindBuffer(GL_ARRAY_BUFFER, m_vbo);
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, m_wireEbo);
        glBufferData(
            GL_ELEMENT_ARRAY_BUFFER,
            static_cast<GLsizeiptr>(resolvedWire.size() * sizeof(u16)),
            resolvedWire.data(),
            GL_STATIC_DRAW
        );
        ConfigureVertexAttribs();
        glBindVertexArray(0);
        m_wireIndexCount = static_cast<u32>(resolvedWire.size());
    }

    glBindBuffer(GL_ARRAY_BUFFER, 0);
    glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, 0);

    m_gpuBytes = static_cast<u64>(vertices.size() * sizeof(Vertex)) +
                 static_cast<u64>(triangleIndices.size() * sizeof(u16)) +
                 static_cast<u64>(resolvedWire.size() * sizeof(u16));
    return true;
}

void Mesh::Destroy() {
    const bool hasCtx = (eglGetCurrentContext() != EGL_NO_CONTEXT);
    if (m_instanceVbo != 0) {
        if (m_instanceMemOwner != nullptr && m_instanceCapacityBytes > 0) {
            m_instanceMemOwner->RemoveInstanceBuffer(static_cast<u64>(m_instanceCapacityBytes), 1);
        }
        if (hasCtx) {
            glDeleteBuffers(1, &m_instanceVbo);
        }
        m_instanceVbo = 0;
    }
    m_instanceCapacityBytes = 0;
    m_instanceMemOwner = nullptr;
    if (m_wireVao != 0) {
        if (hasCtx && glIsVertexArray(m_wireVao)) {
            glDeleteVertexArrays(1, &m_wireVao);
        }
        m_wireVao = 0;
    }
    if (m_wireEbo != 0) {
        if (hasCtx) {
            glDeleteBuffers(1, &m_wireEbo);
        }
        m_wireEbo = 0;
    }
    if (m_vao != 0) {
        if (hasCtx && glIsVertexArray(m_vao)) {
            glDeleteVertexArrays(1, &m_vao);
        }
        m_vao = 0;
    }
    if (m_ebo != 0) {
        if (hasCtx) {
            glDeleteBuffers(1, &m_ebo);
        }
        m_ebo = 0;
    }
    if (m_vbo != 0) {
        if (hasCtx) {
            glDeleteBuffers(1, &m_vbo);
        }
        m_vbo = 0;
    }
    m_gpuBytes = 0;
    m_indexCount = 0;
    m_wireIndexCount = 0;
}

void Mesh::DrawTriangles() const {
    if (m_vao == 0 || m_indexCount == 0) return;
    glBindVertexArray(m_vao);
    glDrawElements(GL_TRIANGLES, static_cast<GLsizei>(m_indexCount), GL_UNSIGNED_SHORT, nullptr);
    glBindVertexArray(0);
}

void Mesh::DrawTrianglesInstanced(
    const Mat4* models,
    const f32* selectedFlags,
    u32 count,
    GpuMemoryTracker* memTracker
) const {
    if (m_vao == 0 || m_indexCount == 0 || models == nullptr || count == 0) return;

    // Reusable thread-local scratch buffer avoids heap allocations per draw batch.
    static thread_local std::vector<InstanceAttribData> scratch;
    scratch.resize(count);
    for (u32 i = 0; i < count; ++i) {
        for (int c = 0; c < 16; ++c) {
            scratch[i].model[c] = models[i].m[c];
        }
        scratch[i].isSelected = (selectedFlags != nullptr) ? selectedFlags[i] : 0.0f;
    }

    const size_t requiredBytes = static_cast<size_t>(count) * sizeof(InstanceAttribData);

    glBindVertexArray(m_vao);

    if (m_instanceVbo == 0) {
        glGenBuffers(1, &m_instanceVbo);
        glBindBuffer(GL_ARRAY_BUFFER, m_instanceVbo);
        const size_t allocBytes = std::max<size_t>(requiredBytes, 64 * sizeof(InstanceAttribData));
        glBufferData(GL_ARRAY_BUFFER, static_cast<GLsizeiptr>(allocBytes), nullptr, GL_DYNAMIC_DRAW);
        m_instanceCapacityBytes = allocBytes;
        m_instanceMemOwner = memTracker;
        if (m_instanceMemOwner != nullptr) {
            m_instanceMemOwner->AddInstanceBuffer(static_cast<u64>(allocBytes), 1);
        }

        constexpr GLsizei kInstStride = static_cast<GLsizei>(sizeof(InstanceAttribData));
        for (GLuint col = 0; col < 4; ++col) {
            const GLuint loc = 4 + col;
            glEnableVertexAttribArray(loc);
            glVertexAttribPointer(
                loc, 4, GL_FLOAT, GL_FALSE, kInstStride,
                reinterpret_cast<const void*>(offsetof(InstanceAttribData, model) + sizeof(f32) * 4 * col)
            );
            glVertexAttribDivisor(loc, 1);
        }
        glEnableVertexAttribArray(8);
        glVertexAttribPointer(
            8, 1, GL_FLOAT, GL_FALSE, kInstStride,
            reinterpret_cast<const void*>(offsetof(InstanceAttribData, isSelected))
        );
        glVertexAttribDivisor(8, 1);
    } else {
        glBindBuffer(GL_ARRAY_BUFFER, m_instanceVbo);
        if (requiredBytes > m_instanceCapacityBytes) {
            const size_t oldBytes = m_instanceCapacityBytes;
            const size_t newBytes = std::max(requiredBytes, oldBytes * 2);
            glBufferData(GL_ARRAY_BUFFER, static_cast<GLsizeiptr>(newBytes), nullptr, GL_DYNAMIC_DRAW);
            m_instanceCapacityBytes = newBytes;
            if (m_instanceMemOwner != nullptr) {
                m_instanceMemOwner->AddInstanceBuffer(static_cast<u64>(newBytes - oldBytes), 0);
            }
        }
    }

    glBufferSubData(GL_ARRAY_BUFFER, 0, static_cast<GLsizeiptr>(requiredBytes), scratch.data());
    glDrawElementsInstanced(
        GL_TRIANGLES,
        static_cast<GLsizei>(m_indexCount),
        GL_UNSIGNED_SHORT,
        nullptr,
        static_cast<GLsizei>(count)
    );

    glBindBuffer(GL_ARRAY_BUFFER, 0);
    glBindVertexArray(0);
}

void Mesh::DrawWireframe() const {
    if (m_wireVao == 0 || m_wireIndexCount == 0) return;
    glBindVertexArray(m_wireVao);
    glDrawElements(GL_LINES, static_cast<GLsizei>(m_wireIndexCount), GL_UNSIGNED_SHORT, nullptr);
    glBindVertexArray(0);
}

Mesh Mesh::CreateCube(f32 size) {
    const f32 h = size * 0.5f;
    const Vec3 white{1.0f, 1.0f, 1.0f};

    const std::vector<Vertex> vertices = {
        // Front (+Z)
        {{-h, -h,  h}, { 0.0f,  0.0f,  1.0f}, white, {0.0f, 0.0f}},
        {{ h, -h,  h}, { 0.0f,  0.0f,  1.0f}, white, {1.0f, 0.0f}},
        {{ h,  h,  h}, { 0.0f,  0.0f,  1.0f}, white, {1.0f, 1.0f}},
        {{-h,  h,  h}, { 0.0f,  0.0f,  1.0f}, white, {0.0f, 1.0f}},
        // Back (-Z)
        {{ h, -h, -h}, { 0.0f,  0.0f, -1.0f}, white, {0.0f, 0.0f}},
        {{-h, -h, -h}, { 0.0f,  0.0f, -1.0f}, white, {1.0f, 0.0f}},
        {{-h,  h, -h}, { 0.0f,  0.0f, -1.0f}, white, {1.0f, 1.0f}},
        {{ h,  h, -h}, { 0.0f,  0.0f, -1.0f}, white, {0.0f, 1.0f}},
        // Right (+X)
        {{ h, -h,  h}, { 1.0f,  0.0f,  0.0f}, white, {0.0f, 0.0f}},
        {{ h, -h, -h}, { 1.0f,  0.0f,  0.0f}, white, {1.0f, 0.0f}},
        {{ h,  h, -h}, { 1.0f,  0.0f,  0.0f}, white, {1.0f, 1.0f}},
        {{ h,  h,  h}, { 1.0f,  0.0f,  0.0f}, white, {0.0f, 1.0f}},
        // Left (-X)
        {{-h, -h, -h}, {-1.0f,  0.0f,  0.0f}, white, {0.0f, 0.0f}},
        {{-h, -h,  h}, {-1.0f,  0.0f,  0.0f}, white, {1.0f, 0.0f}},
        {{-h,  h,  h}, {-1.0f,  0.0f,  0.0f}, white, {1.0f, 1.0f}},
        {{-h,  h, -h}, {-1.0f,  0.0f,  0.0f}, white, {0.0f, 1.0f}},
        // Top (+Y)
        {{-h,  h,  h}, { 0.0f,  1.0f,  0.0f}, white, {0.0f, 0.0f}},
        {{ h,  h,  h}, { 0.0f,  1.0f,  0.0f}, white, {1.0f, 0.0f}},
        {{ h,  h, -h}, { 0.0f,  1.0f,  0.0f}, white, {1.0f, 1.0f}},
        {{-h,  h, -h}, { 0.0f,  1.0f,  0.0f}, white, {0.0f, 1.0f}},
        // Bottom (-Y)
        {{-h, -h, -h}, { 0.0f, -1.0f,  0.0f}, white, {0.0f, 0.0f}},
        {{ h, -h, -h}, { 0.0f, -1.0f,  0.0f}, white, {1.0f, 0.0f}},
        {{ h, -h,  h}, { 0.0f, -1.0f,  0.0f}, white, {1.0f, 1.0f}},
        {{-h, -h,  h}, { 0.0f, -1.0f,  0.0f}, white, {0.0f, 1.0f}},
    };

    const std::vector<u16> triIndices = {
         0,  1,  2,   2,  3,  0,
         4,  5,  6,   6,  7,  4,
         8,  9, 10,  10, 11,  8,
        12, 13, 14,  14, 15, 12,
        16, 17, 18,  18, 19, 16,
        20, 21, 22,  22, 23, 20
    };

    const std::vector<u16> wireIndices = {
         0,  1,   1,  2,   2,  3,   3,  0,
         4,  5,   5,  6,   6,  7,   7,  4,
         0,  5,   1,  4,   2,  7,   3,  6
    };

    Mesh mesh;
    mesh.Upload(vertices, triIndices, wireIndices);
    return mesh;
}

Mesh Mesh::CreateSphere(f32 radius, i32 sectors, i32 stacks) {
    std::vector<Vertex> vertices;
    std::vector<u16> indices;
    const Vec3 white{1.0f, 1.0f, 1.0f};

    for (i32 i = 0; i <= stacks; ++i) {
        const f32 stackAngle = kPi * 0.5f - static_cast<f32>(i) * (kPi / static_cast<f32>(stacks));
        const f32 xy = radius * std::cos(stackAngle);
        const f32 y = radius * std::sin(stackAngle);

        for (i32 j = 0; j <= sectors; ++j) {
            const f32 sectorAngle = static_cast<f32>(j) * (2.0f * kPi / static_cast<f32>(sectors));
            const f32 x = xy * std::cos(sectorAngle);
            const f32 z = xy * std::sin(sectorAngle);
            const Vec3 pos{x, y, z};
            const Vec3 normal = pos.Normalized();
            const Vec2 uv{
                static_cast<f32>(j) / static_cast<f32>(sectors),
                static_cast<f32>(i) / static_cast<f32>(stacks)
            };
            vertices.push_back({pos, normal, white, uv});
        }
    }

    for (i32 i = 0; i < stacks; ++i) {
        i32 k1 = i * (sectors + 1);
        i32 k2 = k1 + sectors + 1;
        for (i32 j = 0; j < sectors; ++j, ++k1, ++k2) {
            if (i != 0) {
                indices.push_back(static_cast<u16>(k1));
                indices.push_back(static_cast<u16>(k1 + 1));
                indices.push_back(static_cast<u16>(k2));
            }
            if (i != (stacks - 1)) {
                indices.push_back(static_cast<u16>(k1 + 1));
                indices.push_back(static_cast<u16>(k2 + 1));
                indices.push_back(static_cast<u16>(k2));
            }
        }
    }

    Mesh mesh;
    mesh.Upload(vertices, indices);
    return mesh;
}

Mesh Mesh::CreateCapsule(f32 radius, f32 cylinderHeight, i32 sectors, i32 hemiStacks) {
    std::vector<Vertex> vertices;
    std::vector<u16> indices;
    const Vec3 white{1.0f, 1.0f, 1.0f};
    const f32 halfCyl = cylinderHeight * 0.5f;
    const i32 totalRings = hemiStacks * 2 + 1;

    // Build smooth rings from top pole (+Y) down to bottom pole (-Y), splitting equator for cylinder belt
    for (i32 r = 0; r <= totalRings; ++r) {
        f32 yOffset = 0.0f;
        f32 phi = 0.0f; // 0 = +Y pole, PI = -Y pole
        if (r <= hemiStacks) {
            phi = (static_cast<f32>(r) / static_cast<f32>(hemiStacks)) * (kPi * 0.5f);
            yOffset = halfCyl;
        } else {
            const i32 botStep = r - (hemiStacks + 1);
            phi = kPi * 0.5f + (static_cast<f32>(botStep) / static_cast<f32>(hemiStacks)) * (kPi * 0.5f);
            yOffset = -halfCyl;
        }

        const f32 sinPhi = std::sin(phi);
        const f32 cosPhi = std::cos(phi);
        const f32 vCoord = static_cast<f32>(r) / static_cast<f32>(totalRings);

        for (i32 s = 0; s <= sectors; ++s) {
            const f32 theta = static_cast<f32>(s) * (2.0f * kPi / static_cast<f32>(sectors));
            const Vec3 normal{sinPhi * std::cos(theta), cosPhi, sinPhi * std::sin(theta)};
            const Vec3 pos{
                normal.x * radius,
                yOffset + normal.y * radius,
                normal.z * radius
            };
            const Vec2 uv{static_cast<f32>(s) / static_cast<f32>(sectors), vCoord};
            vertices.push_back({pos, normal.Normalized(), white, uv});
        }
    }

    const i32 ringStride = sectors + 1;
    for (i32 r = 0; r < totalRings; ++r) {
        i32 k1 = r * ringStride;
        i32 k2 = k1 + ringStride;
        for (i32 s = 0; s < sectors; ++s, ++k1, ++k2) {
            if (r != 0) {
                indices.push_back(static_cast<u16>(k1));
                indices.push_back(static_cast<u16>(k1 + 1));
                indices.push_back(static_cast<u16>(k2));
            }
            if (r != (totalRings - 1)) {
                indices.push_back(static_cast<u16>(k1 + 1));
                indices.push_back(static_cast<u16>(k2 + 1));
                indices.push_back(static_cast<u16>(k2));
            }
        }
    }

    Mesh mesh;
    mesh.Upload(vertices, indices);
    return mesh;
}

Mesh Mesh::CreatePlane(f32 size, i32 subdivisions) {
    const i32 div = std::max(1, subdivisions);
    const f32 half = size * 0.5f;
    const f32 step = size / static_cast<f32>(div);
    const Vec3 white{1.0f, 1.0f, 1.0f};
    const Vec3 up{0.0f, 1.0f, 0.0f};

    std::vector<Vertex> vertices;
    std::vector<u16> indices;

    for (i32 z = 0; z <= div; ++z) {
        for (i32 x = 0; x <= div; ++x) {
            const f32 px = -half + static_cast<f32>(x) * step;
            const f32 pz = -half + static_cast<f32>(z) * step;
            const Vec2 uv{
                static_cast<f32>(x) / static_cast<f32>(div),
                static_cast<f32>(z) / static_cast<f32>(div)
            };
            vertices.push_back({{px, 0.0f, pz}, up, white, uv});
        }
    }

    for (i32 z = 0; z < div; ++z) {
        for (i32 x = 0; x < div; ++x) {
            const u16 tl = static_cast<u16>(z * (div + 1) + x);
            const u16 tr = static_cast<u16>(tl + 1);
            const u16 bl = static_cast<u16>(tl + div + 1);
            const u16 br = static_cast<u16>(bl + 1);
            // Counter-clockwise facing +Y
            indices.push_back(tl);
            indices.push_back(bl);
            indices.push_back(tr);
            indices.push_back(tr);
            indices.push_back(bl);
            indices.push_back(br);
        }
    }

    const std::vector<u16> borderWire = {0, 1, 1, 3, 3, 2, 2, 0};
    Mesh mesh;
    mesh.Upload(vertices, indices, div == 1 ? borderWire : std::vector<u16>{});
    return mesh;
}

Mesh Mesh::CreateCylinder(f32 radius, f32 height, i32 segments) {
    const f32 halfH = height * 0.5f;
    const Vec3 white{1.0f, 1.0f, 1.0f};
    std::vector<Vertex> vertices;
    std::vector<u16> indices;

    // Side ring vertices
    for (i32 i = 0; i <= segments; ++i) {
        const f32 theta = static_cast<f32>(i) * (2.0f * kPi / static_cast<f32>(segments));
        const f32 cx = std::cos(theta);
        const f32 sz = std::sin(theta);
        const f32 u = static_cast<f32>(i) / static_cast<f32>(segments);
        const Vec3 normal{cx, 0.0f, sz};

        vertices.push_back({{cx * radius, -halfH, sz * radius}, normal, white, {u, 0.0f}});
        vertices.push_back({{cx * radius,  halfH, sz * radius}, normal, white, {u, 1.0f}});
    }

    for (i32 i = 0; i < segments; ++i) {
        const u16 a = static_cast<u16>(i * 2);
        const u16 b = static_cast<u16>(a + 1);
        const u16 c = static_cast<u16>(a + 2);
        const u16 d = static_cast<u16>(a + 3);
        indices.push_back(a); indices.push_back(c); indices.push_back(b);
        indices.push_back(b); indices.push_back(c); indices.push_back(d);
    }

    // Top cap
    const u16 topCenterIdx = static_cast<u16>(vertices.size());
    vertices.push_back({{0.0f, halfH, 0.0f}, {0.0f, 1.0f, 0.0f}, white, {0.5f, 0.5f}});
    for (i32 i = 0; i <= segments; ++i) {
        const f32 theta = static_cast<f32>(i) * (2.0f * kPi / static_cast<f32>(segments));
        const f32 cx = std::cos(theta);
        const f32 sz = std::sin(theta);
        vertices.push_back({{cx * radius, halfH, sz * radius}, {0.0f, 1.0f, 0.0f}, white, {cx * 0.5f + 0.5f, sz * 0.5f + 0.5f}});
    }
    for (i32 i = 0; i < segments; ++i) {
        indices.push_back(topCenterIdx);
        indices.push_back(static_cast<u16>(topCenterIdx + 2 + i));
        indices.push_back(static_cast<u16>(topCenterIdx + 1 + i));
    }

    // Bottom cap
    const u16 botCenterIdx = static_cast<u16>(vertices.size());
    vertices.push_back({{0.0f, -halfH, 0.0f}, {0.0f, -1.0f, 0.0f}, white, {0.5f, 0.5f}});
    for (i32 i = 0; i <= segments; ++i) {
        const f32 theta = static_cast<f32>(i) * (2.0f * kPi / static_cast<f32>(segments));
        const f32 cx = std::cos(theta);
        const f32 sz = std::sin(theta);
        vertices.push_back({{cx * radius, -halfH, sz * radius}, {0.0f, -1.0f, 0.0f}, white, {cx * 0.5f + 0.5f, sz * 0.5f + 0.5f}});
    }
    for (i32 i = 0; i < segments; ++i) {
        indices.push_back(botCenterIdx);
        indices.push_back(static_cast<u16>(botCenterIdx + 1 + i));
        indices.push_back(static_cast<u16>(botCenterIdx + 2 + i));
    }

    Mesh mesh;
    mesh.Upload(vertices, indices);
    return mesh;
}

Mesh Mesh::CreateCone(f32 radius, f32 height, i32 segments) {
    const f32 halfH = height * 0.5f;
    const Vec3 white{1.0f, 1.0f, 1.0f};
    std::vector<Vertex> vertices;
    std::vector<u16> indices;

    const f32 slopeY = radius / std::sqrt(radius * radius + height * height);
    const f32 slopeXZ = height / std::sqrt(radius * radius + height * height);

    for (i32 i = 0; i < segments; ++i) {
        const f32 t0 = static_cast<f32>(i) * (2.0f * kPi / static_cast<f32>(segments));
        const f32 t1 = static_cast<f32>(i + 1) * (2.0f * kPi / static_cast<f32>(segments));
        const f32 tm = 0.5f * (t0 + t1);

        const Vec3 n0{std::cos(t0) * slopeXZ, slopeY, std::sin(t0) * slopeXZ};
        const Vec3 n1{std::cos(t1) * slopeXZ, slopeY, std::sin(t1) * slopeXZ};
        const Vec3 na{std::cos(tm) * slopeXZ, slopeY, std::sin(tm) * slopeXZ};

        const u16 baseIdx = static_cast<u16>(vertices.size());
        vertices.push_back({{std::cos(t0) * radius, -halfH, std::sin(t0) * radius}, n0, white, {0.0f, 0.0f}});
        vertices.push_back({{std::cos(t1) * radius, -halfH, std::sin(t1) * radius}, n1, white, {1.0f, 0.0f}});
        vertices.push_back({{0.0f, halfH, 0.0f}, na, white, {0.5f, 1.0f}});
        indices.push_back(baseIdx);
        indices.push_back(static_cast<u16>(baseIdx + 2));
        indices.push_back(static_cast<u16>(baseIdx + 1));
    }

    // Bottom cap
    const u16 botCenter = static_cast<u16>(vertices.size());
    vertices.push_back({{0.0f, -halfH, 0.0f}, {0.0f, -1.0f, 0.0f}, white, {0.5f, 0.5f}});
    for (i32 i = 0; i <= segments; ++i) {
        const f32 t = static_cast<f32>(i) * (2.0f * kPi / static_cast<f32>(segments));
        vertices.push_back({{std::cos(t) * radius, -halfH, std::sin(t) * radius}, {0.0f, -1.0f, 0.0f}, white, {0.5f, 0.5f}});
    }
    for (i32 i = 0; i < segments; ++i) {
        indices.push_back(botCenter);
        indices.push_back(static_cast<u16>(botCenter + 1 + i));
        indices.push_back(static_cast<u16>(botCenter + 2 + i));
    }

    Mesh mesh;
    mesh.Upload(vertices, indices);
    return mesh;
}

Mesh Mesh::CreateFromObjSource(const std::string& objSource) {
    std::vector<Vec3> positions;
    std::vector<Vec3> normals;
    std::vector<Vec2> uvs;
    std::vector<Vertex> outVertices;
    std::vector<u16> outIndices;

    std::istringstream stream(objSource);
    std::string line;
    const Vec3 white{1.0f, 1.0f, 1.0f};

    auto resolveObjIndex = [](i32 rawIdx, size_t count) -> i32 {
        if (rawIdx > 0) {
            const size_t idx = static_cast<size_t>(rawIdx - 1);
            return (idx < count) ? static_cast<i32>(idx) : -1;
        }
        if (rawIdx < 0) {
            const i64 resolved = static_cast<i64>(count) + static_cast<i64>(rawIdx);
            return (resolved >= 0 && static_cast<size_t>(resolved) < count) ? static_cast<i32>(resolved) : -1;
        }
        return -1;
    };

    auto parseFaceVertex = [&](const std::string& token) -> u16 {
        i32 pIdx = 0;
        i32 tIdx = 0;
        i32 nIdx = 0;
        const size_t s1 = token.find('/');
        if (s1 == std::string::npos) {
            pIdx = std::atoi(token.c_str());
        } else {
            pIdx = std::atoi(token.substr(0, s1).c_str());
            const size_t s2 = token.find('/', s1 + 1);
            if (s2 == std::string::npos) {
                tIdx = std::atoi(token.substr(s1 + 1).c_str());
            } else {
                if (s2 > s1 + 1) {
                    tIdx = std::atoi(token.substr(s1 + 1, s2 - s1 - 1).c_str());
                }
                nIdx = std::atoi(token.substr(s2 + 1).c_str());
            }
        }

        Vertex v{};
        v.color = white;
        const i32 rp = resolveObjIndex(pIdx, positions.size());
        const i32 rt = resolveObjIndex(tIdx, uvs.size());
        const i32 rn = resolveObjIndex(nIdx, normals.size());
        if (rp >= 0) v.position = positions[static_cast<size_t>(rp)];
        if (rt >= 0) v.uv = uvs[static_cast<size_t>(rt)];
        v.normal = (rn >= 0) ? normals[static_cast<size_t>(rn)] : Vec3{0.0f, 1.0f, 0.0f};

        const u16 index = static_cast<u16>(outVertices.size());
        outVertices.push_back(v);
        return index;
    };

    while (std::getline(stream, line)) {
        if (line.empty() || line[0] == '#') continue;
        std::istringstream ls(line);
        std::string prefix;
        ls >> prefix;
        if (prefix == "v") {
            f32 x = 0, y = 0, z = 0;
            if (ls >> x >> y >> z) positions.push_back({x, y, z});
        } else if (prefix == "vn") {
            f32 x = 0, y = 1, z = 0;
            if (ls >> x >> y >> z) normals.push_back(Vec3{x, y, z}.Normalized());
        } else if (prefix == "vt") {
            f32 u = 0, v = 0;
            if (ls >> u >> v) uvs.push_back({u, v});
        } else if (prefix == "f") {
            std::vector<std::string> tokens;
            std::string tok;
            while (ls >> tok) tokens.push_back(tok);
            if (tokens.size() < 3 || outVertices.size() + tokens.size() > 65000) continue;

            std::vector<u16> faceVerts;
            faceVerts.reserve(tokens.size());
            for (const auto& t : tokens) {
                faceVerts.push_back(parseFaceVertex(t));
            }
            // Fan triangulate polygons
            for (size_t i = 1; i + 1 < faceVerts.size(); ++i) {
                const u16 i0 = faceVerts[0];
                const u16 i1 = faceVerts[i];
                const u16 i2 = faceVerts[i + 1];
                if (normals.empty()) {
                    const Vec3 e1 = outVertices[i1].position - outVertices[i0].position;
                    const Vec3 e2 = outVertices[i2].position - outVertices[i0].position;
                    const Vec3 fn = Vec3::Cross(e1, e2).Normalized();
                    outVertices[i0].normal = fn;
                    outVertices[i1].normal = fn;
                    outVertices[i2].normal = fn;
                }
                outIndices.push_back(i0);
                outIndices.push_back(i1);
                outIndices.push_back(i2);
            }
        }
    }

    Mesh mesh;
    if (!outVertices.empty() && !outIndices.empty()) {
        mesh.Upload(outVertices, outIndices);
        ASTA_LOGI("Imported OBJ mesh: %zu vertices, %zu triangles", outVertices.size(), outIndices.size() / 3);
    }
    return mesh;
}

Mesh Mesh::CreateSkinnedHumanoid() {
    std::vector<Vertex> vertices;
    std::vector<u16> indices;

    auto appendSkinnedBox = [&](Vec3 center, Vec3 halfExtents, Vec3 color,
                                u32 boneA, u32 boneB, f32 topWeightB) {
        const f32 hx = halfExtents.x;
        const f32 hy = halfExtents.y;
        const f32 hz = halfExtents.z;

        const Vec3 corners[8] = {
            {center.x - hx, center.y - hy, center.z + hz}, // 0 FBL
            {center.x + hx, center.y - hy, center.z + hz}, // 1 FBR
            {center.x + hx, center.y + hy, center.z + hz}, // 2 FTR
            {center.x - hx, center.y + hy, center.z + hz}, // 3 FTL
            {center.x + hx, center.y - hy, center.z - hz}, // 4 BBR
            {center.x - hx, center.y - hy, center.z - hz}, // 5 BBL
            {center.x - hx, center.y + hy, center.z - hz}, // 6 BTL
            {center.x + hx, center.y + hy, center.z - hz}  // 7 BTR
        };

        auto makeVert = [&](const Vec3& p, const Vec3& n, const Vec2& uv) -> Vertex {
            const f32 relY = Clamp((p.y - (center.y - hy)) / std::max(2.0f * hy, 1e-4f), 0.0f, 1.0f);
            const f32 wB = Clamp(relY * topWeightB + (1.0f - relY) * (0.15f * topWeightB), 0.0f, 1.0f);
            const f32 wA = 1.0f - wB;
            Vertex v{};
            v.position = p;
            v.normal = n;
            v.color = color;
            v.uv = uv;
            v.boneIndices = {static_cast<f32>(boneA), static_cast<f32>(boneB), 0.0f, 0.0f};
            v.boneWeights = {wA, wB, 0.0f, 0.0f};
            return v;
        };

        struct FaceSpec { int i0, i1, i2, i3; Vec3 n; };
        const FaceSpec faces[6] = {
            {0, 1, 2, 3, { 0,  0,  1}},
            {4, 5, 6, 7, { 0,  0, -1}},
            {1, 4, 7, 2, { 1,  0,  0}},
            {5, 0, 3, 6, {-1,  0,  0}},
            {3, 2, 7, 6, { 0,  1,  0}},
            {5, 4, 1, 0, { 0, -1,  0}}
        };

        for (const FaceSpec& f : faces) {
            const u16 base = static_cast<u16>(vertices.size());
            vertices.push_back(makeVert(corners[f.i0], f.n, {0.0f, 0.0f}));
            vertices.push_back(makeVert(corners[f.i1], f.n, {1.0f, 0.0f}));
            vertices.push_back(makeVert(corners[f.i2], f.n, {1.0f, 1.0f}));
            vertices.push_back(makeVert(corners[f.i3], f.n, {0.0f, 1.0f}));
            indices.push_back(base);
            indices.push_back(static_cast<u16>(base + 1));
            indices.push_back(static_cast<u16>(base + 2));
            indices.push_back(static_cast<u16>(base + 2));
            indices.push_back(static_cast<u16>(base + 3));
            indices.push_back(base);
        }
    };

    // Match AnimationCore::CreateHumanoidSkeleton() 12-bone proportions (height ~1.92m)
    const Vec3 suitDark{0.18f, 0.24f, 0.34f};
    const Vec3 suitArmor{0.25f, 0.56f, 0.92f};
    const Vec3 accentCyan{0.22f, 0.84f, 0.96f};
    const Vec3 visorAmber{0.98f, 0.72f, 0.22f};
    const Vec3 bootMetal{0.34f, 0.38f, 0.44f};

    // 0: Pelvis, 1: Spine, 2: Chest, 3: Head
    appendSkinnedBox({0.0f, 0.92f, 0.0f},  {0.17f, 0.11f, 0.11f}, suitDark,   0, 1, 0.25f);
    appendSkinnedBox({0.0f, 1.15f, 0.0f},  {0.15f, 0.14f, 0.10f}, suitDark,   1, 2, 0.35f);
    appendSkinnedBox({0.0f, 1.44f, 0.0f},  {0.21f, 0.17f, 0.13f}, suitArmor,  2, 1, 0.15f);
    appendSkinnedBox({0.0f, 1.77f, 0.0f},  {0.12f, 0.14f, 0.13f}, accentCyan, 3, 2, 0.05f);
    appendSkinnedBox({0.0f, 1.78f, 0.135f},{0.09f, 0.045f,0.02f}, visorAmber, 3, 3, 0.0f);

    // 4..5: Left Arm & Forearm
    appendSkinnedBox({-0.28f, 1.41f, 0.0f}, {0.065f, 0.16f, 0.065f}, suitArmor, 4, 2, 0.22f);
    appendSkinnedBox({-0.28f, 1.09f, 0.0f}, {0.055f, 0.16f, 0.055f}, bootMetal, 5, 4, 0.35f);

    // 6..7: Right Arm & Forearm
    appendSkinnedBox({0.28f, 1.41f, 0.0f},  {0.065f, 0.16f, 0.065f}, suitArmor, 6, 2, 0.22f);
    appendSkinnedBox({0.28f, 1.09f, 0.0f},  {0.055f, 0.16f, 0.055f}, bootMetal, 7, 6, 0.35f);

    // 8..9: Left Thigh & Shin/Boot
    appendSkinnedBox({-0.13f, 0.65f, 0.0f}, {0.075f, 0.21f, 0.075f}, suitDark,  8, 0, 0.25f);
    appendSkinnedBox({-0.13f, 0.22f, 0.02f},{0.068f, 0.22f, 0.095f}, bootMetal, 9, 8, 0.30f);

    // 10..11: Right Thigh & Shin/Boot
    appendSkinnedBox({0.13f, 0.65f, 0.0f},  {0.075f, 0.21f, 0.075f}, suitDark, 10, 0, 0.25f);
    appendSkinnedBox({0.13f, 0.22f, 0.02f}, {0.068f, 0.22f, 0.095f}, bootMetal,11,10, 0.30f);

    Mesh mesh;
    mesh.Upload(vertices, indices);
    return mesh;
}

Mesh Mesh::CreateFromSkeletalObjSource(const std::string& objSource) {
    struct SkinPair {
        Vec4 indices{0.0f, 0.0f, 0.0f, 0.0f};
        Vec4 weights{1.0f, 0.0f, 0.0f, 0.0f};
    };

    std::vector<Vec3> positions;
    std::vector<SkinPair> posSkins;
    std::vector<Vec3> normals;
    std::vector<Vec2> uvs;
    std::vector<Vertex> outVertices;
    std::vector<u16> outIndices;

    std::istringstream stream(objSource);
    std::string line;
    const Vec3 white{1.0f, 1.0f, 1.0f};

    auto resolveObjIndex = [](i32 rawIdx, size_t count) -> i32 {
        if (rawIdx > 0) {
            const size_t idx = static_cast<size_t>(rawIdx - 1);
            return (idx < count) ? static_cast<i32>(idx) : -1;
        }
        if (rawIdx < 0) {
            const i64 resolved = static_cast<i64>(count) + static_cast<i64>(rawIdx);
            return (resolved >= 0 && static_cast<size_t>(resolved) < count) ? static_cast<i32>(resolved) : -1;
        }
        return -1;
    };

    auto parseFaceVertex = [&](const std::string& token) -> u16 {
        i32 pIdx = 0;
        i32 tIdx = 0;
        i32 nIdx = 0;
        const size_t s1 = token.find('/');
        if (s1 == std::string::npos) {
            pIdx = std::atoi(token.c_str());
        } else {
            pIdx = std::atoi(token.substr(0, s1).c_str());
            const size_t s2 = token.find('/', s1 + 1);
            if (s2 == std::string::npos) {
                tIdx = std::atoi(token.substr(s1 + 1).c_str());
            } else {
                if (s2 > s1 + 1) {
                    tIdx = std::atoi(token.substr(s1 + 1, s2 - s1 - 1).c_str());
                }
                nIdx = std::atoi(token.substr(s2 + 1).c_str());
            }
        }

        Vertex v{};
        v.color = white;
        const i32 rp = resolveObjIndex(pIdx, positions.size());
        const i32 rt = resolveObjIndex(tIdx, uvs.size());
        const i32 rn = resolveObjIndex(nIdx, normals.size());
        if (rp >= 0) {
            v.position = positions[static_cast<size_t>(rp)];
            if (static_cast<size_t>(rp) < posSkins.size()) {
                v.boneIndices = posSkins[static_cast<size_t>(rp)].indices;
                v.boneWeights = posSkins[static_cast<size_t>(rp)].weights;
            }
        }
        if (rt >= 0) v.uv = uvs[static_cast<size_t>(rt)];
        v.normal = (rn >= 0) ? normals[static_cast<size_t>(rn)] : Vec3{0.0f, 1.0f, 0.0f};

        const u16 index = static_cast<u16>(outVertices.size());
        outVertices.push_back(v);
        return index;
    };

    while (std::getline(stream, line)) {
        if (line.empty()) continue;
        std::istringstream ls(line);
        std::string prefix;
        ls >> prefix;
        if (prefix == "#" || prefix == "mtllib" || prefix == "usemtl" || prefix == "o" || prefix == "g") {
            continue;
        }
        if (prefix == "v") {
            f32 x = 0, y = 0, z = 0;
            if (ls >> x >> y >> z) {
                positions.push_back({x, y, z});
                posSkins.push_back({});
            }
        } else if (prefix == "bw") {
            // Optional skeletal weight record mapped to most recently pushed vertex: bw b0 w0 b1 w1 [b2 w2 b3 w3]
            if (!posSkins.empty()) {
                i32 b[4] = {0, 0, 0, 0};
                f32 w[4] = {0.0f, 0.0f, 0.0f, 0.0f};
                i32 idx = 0;
                while (idx < 4 && (ls >> b[idx] >> w[idx])) {
                    ++idx;
                }
                const f32 sum = w[0] + w[1] + w[2] + w[3];
                if (sum > 1e-6f) {
                    const f32 inv = 1.0f / sum;
                    posSkins.back().indices = {
                        static_cast<f32>(Clamp(b[0], 0, 31)),
                        static_cast<f32>(Clamp(b[1], 0, 31)),
                        static_cast<f32>(Clamp(b[2], 0, 31)),
                        static_cast<f32>(Clamp(b[3], 0, 31))
                    };
                    posSkins.back().weights = {w[0] * inv, w[1] * inv, w[2] * inv, w[3] * inv};
                }
            }
        } else if (prefix == "vn") {
            f32 x = 0, y = 1, z = 0;
            if (ls >> x >> y >> z) normals.push_back(Vec3{x, y, z}.Normalized());
        } else if (prefix == "vt") {
            f32 u = 0, v = 0;
            if (ls >> u >> v) uvs.push_back({u, v});
        } else if (prefix == "f") {
            std::vector<std::string> tokens;
            std::string tok;
            while (ls >> tok) tokens.push_back(tok);
            if (tokens.size() < 3 || outVertices.size() + tokens.size() > 65000) continue;

            std::vector<u16> faceVerts;
            faceVerts.reserve(tokens.size());
            for (const auto& t : tokens) {
                faceVerts.push_back(parseFaceVertex(t));
            }
            for (size_t i = 1; i + 1 < faceVerts.size(); ++i) {
                const u16 i0 = faceVerts[0];
                const u16 i1 = faceVerts[i];
                const u16 i2 = faceVerts[i + 1];
                if (normals.empty()) {
                    const Vec3 e1 = outVertices[i1].position - outVertices[i0].position;
                    const Vec3 e2 = outVertices[i2].position - outVertices[i0].position;
                    const Vec3 fn = Vec3::Cross(e1, e2).Normalized();
                    outVertices[i0].normal = fn;
                    outVertices[i1].normal = fn;
                    outVertices[i2].normal = fn;
                }
                outIndices.push_back(i0);
                outIndices.push_back(i1);
                outIndices.push_back(i2);
            }
        }
    }

    // Fallback automatic height-based humanoid skinning if no explicit 'bw' rows existed.
    bool hasCustomWeights = false;
    for (const SkinPair& sp : posSkins) {
        if (sp.indices.x > 0.5f || sp.weights.y > 0.001f) {
            hasCustomWeights = true;
            break;
        }
    }
    if (!hasCustomWeights && !outVertices.empty()) {
        f32 minY = outVertices[0].position.y;
        f32 maxY = outVertices[0].position.y;
        for (const Vertex& v : outVertices) {
            minY = std::min(minY, v.position.y);
            maxY = std::max(maxY, v.position.y);
        }
        const f32 height = std::max(maxY - minY, 0.01f);
        for (Vertex& v : outVertices) {
            const f32 h = (v.position.y - minY) / height;
            if (h > 0.80f) {
                v.boneIndices = {3.0f, 2.0f, 0.0f, 0.0f};
                v.boneWeights = {0.85f, 0.15f, 0.0f, 0.0f};
            } else if (h > 0.58f) {
                if (v.position.x < -0.22f) {
                    v.boneIndices = {4.0f, 2.0f, 0.0f, 0.0f};
                    v.boneWeights = {0.8f, 0.2f, 0.0f, 0.0f};
                } else if (v.position.x > 0.22f) {
                    v.boneIndices = {6.0f, 2.0f, 0.0f, 0.0f};
                    v.boneWeights = {0.8f, 0.2f, 0.0f, 0.0f};
                } else {
                    v.boneIndices = {2.0f, 1.0f, 0.0f, 0.0f};
                    v.boneWeights = {0.8f, 0.2f, 0.0f, 0.0f};
                }
            } else if (h > 0.42f) {
                v.boneIndices = {0.0f, 1.0f, 0.0f, 0.0f};
                v.boneWeights = {0.75f, 0.25f, 0.0f, 0.0f};
            } else if (h > 0.22f) {
                if (v.position.x < 0.0f) {
                    v.boneIndices = {8.0f, 0.0f, 0.0f, 0.0f};
                    v.boneWeights = {0.85f, 0.15f, 0.0f, 0.0f};
                } else {
                    v.boneIndices = {10.0f, 0.0f, 0.0f, 0.0f};
                    v.boneWeights = {0.85f, 0.15f, 0.0f, 0.0f};
                }
            } else {
                if (v.position.x < 0.0f) {
                    v.boneIndices = {9.0f, 8.0f, 0.0f, 0.0f};
                    v.boneWeights = {0.85f, 0.15f, 0.0f, 0.0f};
                } else {
                    v.boneIndices = {11.0f, 10.0f, 0.0f, 0.0f};
                    v.boneWeights = {0.85f, 0.15f, 0.0f, 0.0f};
                }
            }
        }
    }

    Mesh mesh;
    if (!outVertices.empty() && !outIndices.empty()) {
        mesh.Upload(outVertices, outIndices);
        ASTA_LOGI("Imported skeletal OBJ mesh: %zu vertices, %zu triangles", outVertices.size(), outIndices.size() / 3);
    }
    return mesh;
}

// ======================== LineMesh ========================

LineMesh::~LineMesh() {
    Destroy();
}

LineMesh::LineMesh(LineMesh&& other) noexcept
    : m_vao(other.m_vao), m_vbo(other.m_vbo), m_vertexCount(other.m_vertexCount) {
    other.m_vao = 0;
    other.m_vbo = 0;
    other.m_vertexCount = 0;
}

LineMesh& LineMesh::operator=(LineMesh&& other) noexcept {
    if (this != &other) {
        Destroy();
        m_vao = other.m_vao;
        m_vbo = other.m_vbo;
        m_vertexCount = other.m_vertexCount;
        other.m_vao = 0;
        other.m_vbo = 0;
        other.m_vertexCount = 0;
    }
    return *this;
}

bool LineMesh::Upload(const std::vector<LineVertex>& vertices) {
    Destroy();
    if (vertices.empty() || eglGetCurrentContext() == EGL_NO_CONTEXT) return false;

    glGenVertexArrays(1, &m_vao);
    glGenBuffers(1, &m_vbo);

    glBindVertexArray(m_vao);
    glBindBuffer(GL_ARRAY_BUFFER, m_vbo);
    glBufferData(
        GL_ARRAY_BUFFER,
        static_cast<GLsizeiptr>(vertices.size() * sizeof(LineVertex)),
        vertices.data(),
        GL_STATIC_DRAW
    );

    constexpr GLsizei kStride = static_cast<GLsizei>(sizeof(LineVertex));
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, kStride,
                          reinterpret_cast<const void*>(offsetof(LineVertex, position)));
    glEnableVertexAttribArray(1);
    glVertexAttribPointer(1, 4, GL_FLOAT, GL_FALSE, kStride,
                          reinterpret_cast<const void*>(offsetof(LineVertex, color)));

    glBindVertexArray(0);
    glBindBuffer(GL_ARRAY_BUFFER, 0);

    m_vertexCount = static_cast<u32>(vertices.size());
    return true;
}

bool LineMesh::UpdateDynamic(const std::vector<LineVertex>& vertices) {
    if (vertices.empty() || eglGetCurrentContext() == EGL_NO_CONTEXT) {
        m_vertexCount = 0;
        return false;
    }
    if (m_vao == 0 || m_vbo == 0) {
        glGenVertexArrays(1, &m_vao);
        glGenBuffers(1, &m_vbo);
        glBindVertexArray(m_vao);
        glBindBuffer(GL_ARRAY_BUFFER, m_vbo);
        constexpr GLsizei kStride = static_cast<GLsizei>(sizeof(LineVertex));
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, kStride,
                              reinterpret_cast<const void*>(offsetof(LineVertex, position)));
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 4, GL_FLOAT, GL_FALSE, kStride,
                              reinterpret_cast<const void*>(offsetof(LineVertex, color)));
    } else {
        glBindBuffer(GL_ARRAY_BUFFER, m_vbo);
    }
    glBufferData(
        GL_ARRAY_BUFFER,
        static_cast<GLsizeiptr>(vertices.size() * sizeof(LineVertex)),
        vertices.data(),
        GL_DYNAMIC_DRAW
    );
    glBindVertexArray(0);
    glBindBuffer(GL_ARRAY_BUFFER, 0);
    m_vertexCount = static_cast<u32>(vertices.size());
    return true;
}

void LineMesh::Destroy() {
    const bool hasCtx = (eglGetCurrentContext() != EGL_NO_CONTEXT);
    if (m_vao != 0) {
        if (hasCtx && glIsVertexArray(m_vao)) {
            glDeleteVertexArrays(1, &m_vao);
        }
        m_vao = 0;
    }
    if (m_vbo != 0) {
        if (hasCtx) {
            glDeleteBuffers(1, &m_vbo);
        }
        m_vbo = 0;
    }
    m_vertexCount = 0;
}

void LineMesh::Draw() const {
    if (m_vao == 0 || m_vertexCount == 0) return;
    glBindVertexArray(m_vao);
    glDrawArrays(GL_LINES, 0, static_cast<GLsizei>(m_vertexCount));
    glBindVertexArray(0);
}

LineMesh LineMesh::CreateGrid(i32 halfExtent, f32 spacing) {
    std::vector<LineVertex> lines;
    const f32 maxCoord = static_cast<f32>(halfExtent) * spacing;
    const f32 yLevel = 0.002f;

    for (i32 i = -halfExtent; i <= halfExtent; ++i) {
        const f32 pos = static_cast<f32>(i) * spacing;
        const bool isCenter = (i == 0);
        const bool isMajor = (i % 4 == 0);

        const Vec4 color = isCenter
            ? Vec4{0.32f, 0.42f, 0.56f, 0.72f}
            : (isMajor
                ? Vec4{0.22f, 0.29f, 0.39f, 0.50f}
                : Vec4{0.15f, 0.20f, 0.28f, 0.30f});

        lines.push_back({{pos, yLevel, -maxCoord}, color});
        lines.push_back({{pos, yLevel,  maxCoord}, color});
        lines.push_back({{-maxCoord, yLevel, pos}, color});
        lines.push_back({{ maxCoord, yLevel, pos}, color});
    }

    LineMesh mesh;
    mesh.Upload(lines);
    return mesh;
}

LineMesh LineMesh::CreateAxes(f32 axisLength) {
    const f32 yBase = 0.01f;
    const std::vector<LineVertex> axes = {
        {{0.0f, yBase, 0.0f}, {0.94f, 0.27f, 0.27f, 0.95f}},
        {{axisLength, yBase, 0.0f}, {0.94f, 0.27f, 0.27f, 0.95f}},
        {{0.0f, yBase, 0.0f}, {0.06f, 0.73f, 0.51f, 0.95f}},
        {{0.0f, yBase + axisLength * 0.85f, 0.0f}, {0.06f, 0.73f, 0.51f, 0.95f}},
        {{0.0f, yBase, 0.0f}, {0.22f, 0.74f, 0.97f, 0.95f}},
        {{0.0f, yBase, axisLength}, {0.22f, 0.74f, 0.97f, 0.95f}},
    };

    LineMesh mesh;
    mesh.Upload(axes);
    return mesh;
}

LineMesh LineMesh::CreateGizmoTranslate(f32 length) {
    const Vec4 r{0.98f, 0.28f, 0.28f, 1.0f};
    const Vec4 g{0.18f, 0.86f, 0.45f, 1.0f};
    const Vec4 b{0.22f, 0.72f, 0.98f, 1.0f};
    const f32 tip = length * 0.20f;
    const f32 back = length - tip;

    const std::vector<LineVertex> verts = {
        // +X arrow
        {{0, 0, 0}, r}, {{length, 0, 0}, r},
        {{length, 0, 0}, r}, {{back, tip * 0.5f, 0}, r},
        {{length, 0, 0}, r}, {{back, -tip * 0.5f, 0}, r},
        // +Y arrow
        {{0, 0, 0}, g}, {{0, length, 0}, g},
        {{0, length, 0}, g}, {{tip * 0.5f, back, 0}, g},
        {{0, length, 0}, g}, {{-tip * 0.5f, back, 0}, g},
        // +Z arrow
        {{0, 0, 0}, b}, {{0, 0, length}, b},
        {{0, 0, length}, b}, {{0, tip * 0.5f, back}, b},
        {{0, 0, length}, b}, {{0, -tip * 0.5f, back}, b},
    };
    LineMesh mesh;
    mesh.Upload(verts);
    return mesh;
}

LineMesh LineMesh::CreateGizmoRotate(f32 radius, i32 segments) {
    std::vector<LineVertex> verts;
    const Vec4 r{0.98f, 0.28f, 0.28f, 0.95f};
    const Vec4 g{0.18f, 0.86f, 0.45f, 0.95f};
    const Vec4 b{0.22f, 0.72f, 0.98f, 0.95f};

    for (i32 i = 0; i < segments; ++i) {
        const f32 a0 = static_cast<f32>(i) * (2.0f * kPi / static_cast<f32>(segments));
        const f32 a1 = static_cast<f32>(i + 1) * (2.0f * kPi / static_cast<f32>(segments));
        const f32 c0 = std::cos(a0) * radius;
        const f32 s0 = std::sin(a0) * radius;
        const f32 c1 = std::cos(a1) * radius;
        const f32 s1 = std::sin(a1) * radius;

        // YZ ring (X rotation)
        verts.push_back({{0, c0, s0}, r}); verts.push_back({{0, c1, s1}, r});
        // XZ ring (Y rotation)
        verts.push_back({{c0, 0, s0}, g}); verts.push_back({{c1, 0, s1}, g});
        // XY ring (Z rotation)
        verts.push_back({{c0, s0, 0}, b}); verts.push_back({{c1, s1, 0}, b});
    }
    LineMesh mesh;
    mesh.Upload(verts);
    return mesh;
}

LineMesh LineMesh::CreateGizmoScale(f32 length) {
    const Vec4 r{0.98f, 0.28f, 0.28f, 1.0f};
    const Vec4 g{0.18f, 0.86f, 0.45f, 1.0f};
    const Vec4 b{0.22f, 0.72f, 0.98f, 1.0f};
    const f32 s = length * 0.12f;

    const std::vector<LineVertex> verts = {
        {{0, 0, 0}, r}, {{length, 0, 0}, r},
        {{length, -s, -s}, r}, {{length, s, -s}, r},
        {{length, s, -s}, r}, {{length, s, s}, r},
        {{length, s, s}, r}, {{length, -s, s}, r},
        {{length, -s, s}, r}, {{length, -s, -s}, r},

        {{0, 0, 0}, g}, {{0, length, 0}, g},
        {{-s, length, -s}, g}, {{s, length, -s}, g},
        {{s, length, -s}, g}, {{s, length, s}, g},
        {{s, length, s}, g}, {{-s, length, s}, g},
        {{-s, length, s}, g}, {{-s, length, -s}, g},

        {{0, 0, 0}, b}, {{0, 0, length}, b},
        {{-s, -s, length}, b}, {{s, -s, length}, b},
        {{s, -s, length}, b}, {{s, s, length}, b},
        {{s, s, length}, b}, {{-s, s, length}, b},
        {{-s, s, length}, b}, {{-s, -s, length}, b},
    };
    LineMesh mesh;
    mesh.Upload(verts);
    return mesh;
}

LineMesh LineMesh::CreateLightDiamond(f32 size) {
    const Vec4 amber{1.0f, 0.78f, 0.28f, 0.95f};
    const std::vector<LineVertex> verts = {
        {{0, size, 0}, amber}, {{size, 0, 0}, amber},
        {{0, size, 0}, amber}, {{-size, 0, 0}, amber},
        {{0, size, 0}, amber}, {{0, 0, size}, amber},
        {{0, size, 0}, amber}, {{0, 0, -size}, amber},
        {{0, -size, 0}, amber}, {{size, 0, 0}, amber},
        {{0, -size, 0}, amber}, {{-size, 0, 0}, amber},
        {{0, -size, 0}, amber}, {{0, 0, size}, amber},
        {{0, -size, 0}, amber}, {{0, 0, -size}, amber},
        {{size, 0, 0}, amber}, {{0, 0, size}, amber},
        {{0, 0, size}, amber}, {{-size, 0, 0}, amber},
        {{-size, 0, 0}, amber}, {{0, 0, -size}, amber},
        {{0, 0, -size}, amber}, {{size, 0, 0}, amber},
    };
    LineMesh mesh;
    mesh.Upload(verts);
    return mesh;
}

} // namespace asta
