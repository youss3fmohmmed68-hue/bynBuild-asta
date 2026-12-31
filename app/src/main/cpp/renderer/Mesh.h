#pragma once

#include "core/Types.h"
#include "math/Mat4.h"
#include "math/Vec.h"
#include <GLES3/gl3.h>
#include <cstddef>
#include <string>
#include <vector>

namespace asta {

class GpuMemoryTracker;

struct Vertex {
    Vec3 position;
    Vec3 normal;
    Vec3 color;
    Vec2 uv;
    Vec4 boneIndices{0.0f, 0.0f, 0.0f, 0.0f};
    Vec4 boneWeights{1.0f, 0.0f, 0.0f, 0.0f};
};

struct LineVertex {
    Vec3 position;
    Vec4 color;
};

// RAII OpenGL ES 3.0 indexed triangle mesh with optional wireframe edge EBO and bounding radius.
class Mesh {
public:
    Mesh() = default;
    ~Mesh();

    Mesh(const Mesh&) = delete;
    Mesh& operator=(const Mesh&) = delete;

    Mesh(Mesh&& other) noexcept;
    Mesh& operator=(Mesh&& other) noexcept;

    bool Upload(
        const std::vector<Vertex>& vertices,
        const std::vector<u16>& triangleIndices,
        const std::vector<u16>& wireframeIndices = {}
    );
    void Destroy();

    void DrawTriangles() const;
    void DrawTrianglesInstanced(
        const Mat4* models,
        const f32* selectedFlags,
        u32 count,
        GpuMemoryTracker* memTracker = nullptr
    ) const;
    void DrawWireframe() const;

    bool IsValid() const { return m_vao != 0 && m_indexCount > 0; }
    u32 GetTriangleCount() const { return m_indexCount / 3; }
    u32 GetWireframeLineCount() const { return m_wireIndexCount / 2; }
    u64 GetGpuBytes() const { return m_gpuBytes + static_cast<u64>(m_instanceCapacityBytes); }
    u64 GetStaticGpuBytes() const { return m_gpuBytes; }
    u64 GetInstanceGpuBytes() const { return static_cast<u64>(m_instanceCapacityBytes); }
    const Vec3& GetBoundsMin() const { return m_boundsMin; }
    const Vec3& GetBoundsMax() const { return m_boundsMax; }
    f32 GetBoundingRadius() const { return m_boundingRadius; }

    // Procedural PBR primitives
    static Mesh CreateCube(f32 size = 1.4f);
    static Mesh CreateSphere(f32 radius = 0.78f, i32 sectors = 24, i32 stacks = 16);
    static Mesh CreatePlane(f32 size = 12.0f, i32 subdivisions = 1);
    static Mesh CreateCylinder(f32 radius = 0.6f, f32 height = 1.5f, i32 segments = 24);
    static Mesh CreateCone(f32 radius = 0.7f, f32 height = 1.6f, i32 segments = 24);
    static Mesh CreateCapsule(f32 radius = 0.55f, f32 cylinderHeight = 1.0f, i32 sectors = 24, i32 hemiStacks = 8);

    // Lightweight Wavefront .obj parser for real 3D model imports from the Content Browser
    static Mesh CreateFromObjSource(const std::string& objSource);

    // ASTA 0.6 Articulated 12-bone GPU-skinned humanoid & skeletal .obj/.askel importer
    static Mesh CreateSkinnedHumanoid();
    static Mesh CreateFromSkeletalObjSource(const std::string& objSource);

private:
    void ComputeBounds(const std::vector<Vertex>& vertices);

    GLuint m_vao = 0;
    GLuint m_vbo = 0;
    GLuint m_ebo = 0;
    GLuint m_wireVao = 0;
    GLuint m_wireEbo = 0;
    mutable GLuint m_instanceVbo = 0;
    mutable size_t m_instanceCapacityBytes = 0;
    mutable GpuMemoryTracker* m_instanceMemOwner = nullptr;
    u64 m_gpuBytes = 0;
    u32 m_indexCount = 0;
    u32 m_wireIndexCount = 0;

    Vec3 m_boundsMin{-0.5f, -0.5f, -0.5f};
    Vec3 m_boundsMax{0.5f, 0.5f, 0.5f};
    f32 m_boundingRadius = 0.866f;
};

// RAII OpenGL ES 3.0 line batch for viewport grids, axes, gizmos, and light markers.
class LineMesh {
public:
    LineMesh() = default;
    ~LineMesh();

    LineMesh(const LineMesh&) = delete;
    LineMesh& operator=(const LineMesh&) = delete;

    LineMesh(LineMesh&& other) noexcept;
    LineMesh& operator=(LineMesh&& other) noexcept;

    bool Upload(const std::vector<LineVertex>& vertices);
    bool UpdateDynamic(const std::vector<LineVertex>& vertices);
    void Destroy();
    void Draw() const;

    bool IsValid() const { return m_vao != 0 && m_vertexCount > 0; }
    u32 GetLineCount() const { return m_vertexCount / 2; }

    static LineMesh CreateGrid(i32 halfExtent, f32 spacing);
    static LineMesh CreateAxes(f32 axisLength);
    static LineMesh CreateGizmoTranslate(f32 length);
    static LineMesh CreateGizmoRotate(f32 radius, i32 segments = 32);
    static LineMesh CreateGizmoScale(f32 length);
    static LineMesh CreateLightDiamond(f32 size);

private:
    GLuint m_vao = 0;
    GLuint m_vbo = 0;
    u32 m_vertexCount = 0;
};

} // namespace asta
