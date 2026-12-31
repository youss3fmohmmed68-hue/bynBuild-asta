#pragma once

#include "math/Mat4.h"
#include "math/Vec.h"
#include <algorithm>
#include <array>
#include <cmath>

namespace asta {

struct Plane {
    Vec3 normal{0.0f, 1.0f, 0.0f};
    f32 d = 0.0f; // Plane equation: dot(normal, p) + d >= 0 is inside

    void Normalize() {
        const f32 len = normal.Length();
        if (len > 1e-6f) {
            const f32 inv = 1.0f / len;
            normal.x *= inv;
            normal.y *= inv;
            normal.z *= inv;
            d *= inv;
        }
    }

    f32 SignedDistance(const Vec3& point) const {
        return Vec3::Dot(normal, point) + d;
    }
};

struct BoundingSphere {
    Vec3 center{0.0f, 0.0f, 0.0f};
    f32 radius = 0.0f;
};

struct BoundingBox {
    Vec3 min{0.0f, 0.0f, 0.0f};
    Vec3 max{0.0f, 0.0f, 0.0f};

    static BoundingBox Transform(const BoundingBox& local, const Mat4& world) {
        // Arvo's fast transformed AABB: avoids transforming all 8 corners.
        const Vec3 localCenter = (local.min + local.max) * 0.5f;
        const Vec3 localExtent = (local.max - local.min) * 0.5f;

        const Vec4 wc = world.TransformPoint({localCenter.x, localCenter.y, localCenter.z, 1.0f});
        const Vec3 worldCenter{wc.x, wc.y, wc.z};

        Vec3 worldExtent{
            std::fabs(world.At(0, 0)) * localExtent.x +
                std::fabs(world.At(1, 0)) * localExtent.y +
                std::fabs(world.At(2, 0)) * localExtent.z,
            std::fabs(world.At(0, 1)) * localExtent.x +
                std::fabs(world.At(1, 1)) * localExtent.y +
                std::fabs(world.At(2, 1)) * localExtent.z,
            std::fabs(world.At(0, 2)) * localExtent.x +
                std::fabs(world.At(1, 2)) * localExtent.y +
                std::fabs(world.At(2, 2)) * localExtent.z
        };

        return {worldCenter - worldExtent, worldCenter + worldExtent};
    }
};

// Six-plane camera frustum extracted via Gribb-Hartmann from column-major ViewProjection matrix.
// Works identically for both Perspective and Orthographic projections.
class Frustum {
public:
    enum PlaneIndex : size_t {
        Left = 0,
        Right = 1,
        Bottom = 2,
        Top = 3,
        Near = 4,
        Far = 5
    };

    static Frustum FromViewProjection(const Mat4& vp) {
        Frustum f;
        // Row helpers from column-major Mat4 (row r = [At(0,r), At(1,r), At(2,r), At(3,r)])
        auto row = [&](i32 r) -> Vec4 {
            return {vp.At(0, r), vp.At(1, r), vp.At(2, r), vp.At(3, r)};
        };
        const Vec4 r0 = row(0);
        const Vec4 r1 = row(1);
        const Vec4 r2 = row(2);
        const Vec4 r3 = row(3);

        auto makePlane = [](f32 a, f32 b, f32 c, f32 d) -> Plane {
            Plane p{{a, b, c}, d};
            p.Normalize();
            return p;
        };

        f.m_planes[Left]   = makePlane(r3.x + r0.x, r3.y + r0.y, r3.z + r0.z, r3.w + r0.w);
        f.m_planes[Right]  = makePlane(r3.x - r0.x, r3.y - r0.y, r3.z - r0.z, r3.w - r0.w);
        f.m_planes[Bottom] = makePlane(r3.x + r1.x, r3.y + r1.y, r3.z + r1.z, r3.w + r1.w);
        f.m_planes[Top]    = makePlane(r3.x - r1.x, r3.y - r1.y, r3.z - r1.z, r3.w - r1.w);
        f.m_planes[Near]   = makePlane(r3.x + r2.x, r3.y + r2.y, r3.z + r2.z, r3.w + r2.w);
        f.m_planes[Far]    = makePlane(r3.x - r2.x, r3.y - r2.y, r3.z - r2.z, r3.w - r2.w);
        return f;
    }

    static BoundingSphere TransformSphere(const Vec3& localCenter, f32 localRadius, const Mat4& world) {
        const Vec4 wc = world.TransformPoint({localCenter.x, localCenter.y, localCenter.z, 1.0f});
        const f32 sx = Vec3{world.At(0, 0), world.At(0, 1), world.At(0, 2)}.Length();
        const f32 sy = Vec3{world.At(1, 0), world.At(1, 1), world.At(1, 2)}.Length();
        const f32 sz = Vec3{world.At(2, 0), world.At(2, 1), world.At(2, 2)}.Length();
        const f32 maxScale = std::max({sx, sy, sz});
        return {{wc.x, wc.y, wc.z}, localRadius * maxScale};
    }

    bool IntersectsSphere(const BoundingSphere& sphere) const {
        for (const Plane& p : m_planes) {
            if (p.SignedDistance(sphere.center) < -sphere.radius) {
                return false;
            }
        }
        return true;
    }

    bool IntersectsAABB(const BoundingBox& box) const {
        for (const Plane& p : m_planes) {
            // Positive vertex (farthest corner in direction of plane normal)
            const Vec3 pVertex{
                (p.normal.x >= 0.0f) ? box.max.x : box.min.x,
                (p.normal.y >= 0.0f) ? box.max.y : box.min.y,
                (p.normal.z >= 0.0f) ? box.max.z : box.min.z
            };
            if (p.SignedDistance(pVertex) < 0.0f) {
                return false;
            }
        }
        return true;
    }

    bool IsVisible(const BoundingBox& localBox, f32 localRadius, const Mat4& world) const {
        const Vec3 localCenter = (localBox.min + localBox.max) * 0.5f;
        const BoundingSphere worldSphere = TransformSphere(localCenter, localRadius, world);
        if (!IntersectsSphere(worldSphere)) {
            return false;
        }
        const BoundingBox worldBox = BoundingBox::Transform(localBox, world);
        return IntersectsAABB(worldBox);
    }

    const std::array<Plane, 6>& GetPlanes() const { return m_planes; }

private:
    std::array<Plane, 6> m_planes{};
};

} // namespace asta
