#pragma once

#include "math/Vec.h"
#include <array>
#include <cmath>

namespace asta {

// Column-major 4x4 matrix laid out directly for OpenGL ES 3.0 uniform uploads.
// Element index: m[col * 4 + row].
struct Mat4 {
    std::array<f32, 16> m{};

    constexpr Mat4() = default;

    static constexpr Mat4 Identity() {
        Mat4 result{};
        result.m[0]  = 1.0f;
        result.m[5]  = 1.0f;
        result.m[10] = 1.0f;
        result.m[15] = 1.0f;
        return result;
    }

    const f32* Data() const { return m.data(); }
    f32* Data() { return m.data(); }

    f32& At(i32 col, i32 row) { return m[static_cast<size_t>(col * 4 + row)]; }
    f32 At(i32 col, i32 row) const { return m[static_cast<size_t>(col * 4 + row)]; }

    static Mat4 Multiply(const Mat4& a, const Mat4& b) {
        Mat4 r{};
        for (i32 col = 0; col < 4; ++col) {
            for (i32 row = 0; row < 4; ++row) {
                f32 sum = 0.0f;
                for (i32 k = 0; k < 4; ++k) {
                    sum += a.At(k, row) * b.At(col, k);
                }
                r.At(col, row) = sum;
            }
        }
        return r;
    }

    Mat4 operator*(const Mat4& rhs) const {
        return Multiply(*this, rhs);
    }

    Vec4 TransformPoint(const Vec4& v) const {
        return {
            At(0, 0) * v.x + At(1, 0) * v.y + At(2, 0) * v.z + At(3, 0) * v.w,
            At(0, 1) * v.x + At(1, 1) * v.y + At(2, 1) * v.z + At(3, 1) * v.w,
            At(0, 2) * v.x + At(1, 2) * v.y + At(2, 2) * v.z + At(3, 2) * v.w,
            At(0, 3) * v.x + At(1, 3) * v.y + At(2, 3) * v.z + At(3, 3) * v.w
        };
    }

    Vec3 GetTranslation() const {
        return {At(3, 0), At(3, 1), At(3, 2)};
    }

    static Mat4 Translate(const Vec3& t) {
        Mat4 r = Identity();
        r.At(3, 0) = t.x;
        r.At(3, 1) = t.y;
        r.At(3, 2) = t.z;
        return r;
    }

    static Mat4 Scale(const Vec3& s) {
        Mat4 r{};
        r.At(0, 0) = s.x;
        r.At(1, 1) = s.y;
        r.At(2, 2) = s.z;
        r.At(3, 3) = 1.0f;
        return r;
    }

    static Mat4 RotateX(f32 angleRad) {
        const f32 c = std::cos(angleRad);
        const f32 s = std::sin(angleRad);
        Mat4 r = Identity();
        r.At(1, 1) = c;
        r.At(1, 2) = s;
        r.At(2, 1) = -s;
        r.At(2, 2) = c;
        return r;
    }

    static Mat4 RotateY(f32 angleRad) {
        const f32 c = std::cos(angleRad);
        const f32 s = std::sin(angleRad);
        Mat4 r = Identity();
        r.At(0, 0) = c;
        r.At(0, 2) = -s;
        r.At(2, 0) = s;
        r.At(2, 2) = c;
        return r;
    }

    static Mat4 RotateZ(f32 angleRad) {
        const f32 c = std::cos(angleRad);
        const f32 s = std::sin(angleRad);
        Mat4 r = Identity();
        r.At(0, 0) = c;
        r.At(0, 1) = s;
        r.At(1, 0) = -s;
        r.At(1, 1) = c;
        return r;
    }

    static Mat4 Perspective(f32 fovYRad, f32 aspect, f32 nearPlane, f32 farPlane) {
        const f32 safeAspect = (aspect > 0.001f) ? aspect : 1.0f;
        const f32 tanHalfFov = std::tan(fovYRad * 0.5f);
        const f32 f = 1.0f / tanHalfFov;
        const f32 nf = 1.0f / (nearPlane - farPlane);

        Mat4 r{};
        r.At(0, 0) = f / safeAspect;
        r.At(1, 1) = f;
        r.At(2, 2) = (farPlane + nearPlane) * nf;
        r.At(2, 3) = -1.0f;
        r.At(3, 2) = (2.0f * farPlane * nearPlane) * nf;
        return r;
    }

    static Mat4 Ortho(f32 left, f32 right, f32 bottom, f32 top, f32 nearPlane, f32 farPlane) {
        Mat4 r = Identity();
        const f32 rl = right - left;
        const f32 tb = top - bottom;
        const f32 fn = farPlane - nearPlane;
        if (std::fabs(rl) < 1e-6f || std::fabs(tb) < 1e-6f || std::fabs(fn) < 1e-6f) {
            return r;
        }
        r.At(0, 0) = 2.0f / rl;
        r.At(1, 1) = 2.0f / tb;
        r.At(2, 2) = -2.0f / fn;
        r.At(3, 0) = -(right + left) / rl;
        r.At(3, 1) = -(top + bottom) / tb;
        r.At(3, 2) = -(farPlane + nearPlane) / fn;
        return r;
    }

    static Mat4 LookAt(const Vec3& eye, const Vec3& target, const Vec3& up) {
        const Vec3 f = (target - eye).Normalized();
        Vec3 s = Vec3::Cross(f, up);
        if (s.LengthSq() < 1e-6f) {
            s = Vec3::Cross(f, Vec3{0.0f, 0.0f, 1.0f});
        }
        s = s.Normalized();
        const Vec3 u = Vec3::Cross(s, f);

        Mat4 r = Identity();
        r.At(0, 0) = s.x;
        r.At(1, 0) = s.y;
        r.At(2, 0) = s.z;

        r.At(0, 1) = u.x;
        r.At(1, 1) = u.y;
        r.At(2, 1) = u.z;

        r.At(0, 2) = -f.x;
        r.At(1, 2) = -f.y;
        r.At(2, 2) = -f.z;

        r.At(3, 0) = -Vec3::Dot(s, eye);
        r.At(3, 1) = -Vec3::Dot(u, eye);
        r.At(3, 2) = Vec3::Dot(f, eye);
        return r;
    }

    // Full 4x4 cofactor inverse for unprojecting screen rays into world space.
    bool Inverse(Mat4& out) const {
        const auto& a = m;
        Mat4 inv{};

        inv.m[0] = a[5] * a[10] * a[15] - a[5] * a[11] * a[14] - a[9] * a[6] * a[15]
                 + a[9] * a[7] * a[14] + a[13] * a[6] * a[11] - a[13] * a[7] * a[10];
        inv.m[4] = -a[4] * a[10] * a[15] + a[4] * a[11] * a[14] + a[8] * a[6] * a[15]
                 - a[8] * a[7] * a[14] - a[12] * a[6] * a[11] + a[12] * a[7] * a[10];
        inv.m[8] = a[4] * a[9] * a[15] - a[4] * a[11] * a[13] - a[8] * a[5] * a[15]
                 + a[8] * a[7] * a[13] + a[12] * a[5] * a[11] - a[12] * a[7] * a[9];
        inv.m[12] = -a[4] * a[9] * a[14] + a[4] * a[10] * a[13] + a[8] * a[5] * a[14]
                  - a[8] * a[6] * a[13] - a[12] * a[5] * a[10] + a[12] * a[6] * a[9];

        inv.m[1] = -a[1] * a[10] * a[15] + a[1] * a[11] * a[14] + a[9] * a[2] * a[15]
                 - a[9] * a[3] * a[14] - a[13] * a[2] * a[11] + a[13] * a[3] * a[10];
        inv.m[5] = a[0] * a[10] * a[15] - a[0] * a[11] * a[14] - a[8] * a[2] * a[15]
                 + a[8] * a[3] * a[14] + a[12] * a[2] * a[11] - a[12] * a[3] * a[10];
        inv.m[9] = -a[0] * a[9] * a[15] + a[0] * a[11] * a[13] + a[8] * a[1] * a[15]
                 - a[8] * a[3] * a[13] - a[12] * a[1] * a[11] + a[12] * a[3] * a[9];
        inv.m[13] = a[0] * a[9] * a[14] - a[0] * a[10] * a[13] - a[8] * a[1] * a[14]
                  + a[8] * a[2] * a[13] + a[12] * a[1] * a[10] - a[12] * a[2] * a[9];

        inv.m[2] = a[1] * a[6] * a[15] - a[1] * a[7] * a[14] - a[5] * a[2] * a[15]
                 + a[5] * a[3] * a[14] + a[13] * a[2] * a[7] - a[13] * a[3] * a[6];
        inv.m[6] = -a[0] * a[6] * a[15] + a[0] * a[7] * a[14] + a[4] * a[2] * a[15]
                 - a[4] * a[3] * a[14] - a[12] * a[2] * a[7] + a[12] * a[3] * a[6];
        inv.m[10] = a[0] * a[5] * a[15] - a[0] * a[7] * a[13] - a[4] * a[1] * a[15]
                  + a[4] * a[3] * a[13] + a[12] * a[1] * a[7] - a[12] * a[3] * a[5];
        inv.m[14] = -a[0] * a[5] * a[14] + a[0] * a[6] * a[13] + a[4] * a[1] * a[14]
                  - a[4] * a[2] * a[13] - a[12] * a[1] * a[6] + a[12] * a[2] * a[5];

        inv.m[3] = -a[1] * a[6] * a[11] + a[1] * a[7] * a[10] + a[5] * a[2] * a[11]
                 - a[5] * a[3] * a[10] - a[9] * a[2] * a[7] + a[9] * a[3] * a[6];
        inv.m[7] = a[0] * a[6] * a[11] - a[0] * a[7] * a[10] - a[4] * a[2] * a[11]
                 + a[4] * a[3] * a[10] + a[8] * a[2] * a[7] - a[8] * a[3] * a[6];
        inv.m[11] = -a[0] * a[5] * a[11] + a[0] * a[7] * a[9] + a[4] * a[1] * a[11]
                  - a[4] * a[3] * a[9] - a[8] * a[1] * a[7] + a[8] * a[3] * a[5];
        inv.m[15] = a[0] * a[5] * a[10] - a[0] * a[6] * a[9] - a[4] * a[1] * a[10]
                  + a[4] * a[2] * a[9] + a[8] * a[1] * a[6] - a[8] * a[2] * a[5];

        const f32 det = a[0] * inv.m[0] + a[1] * inv.m[4] + a[2] * inv.m[8] + a[3] * inv.m[12];
        if (std::fabs(det) < 1e-8f) {
            return false;
        }
        const f32 invDet = 1.0f / det;
        for (size_t i = 0; i < 16; ++i) {
            out.m[i] = inv.m[i] * invDet;
        }
        return true;
    }
};

} // namespace asta
