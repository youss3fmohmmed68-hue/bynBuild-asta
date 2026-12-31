#pragma once

#include "core/Types.h"
#include <algorithm>
#include <cmath>

namespace asta {

constexpr f32 kPi = 3.14159265358979323846f;
constexpr f32 kDegToRad = kPi / 180.0f;
constexpr f32 kRadToDeg = 180.0f / kPi;

constexpr f32 Radians(f32 degrees) { return degrees * kDegToRad; }
constexpr f32 Degrees(f32 radians) { return radians * kRadToDeg; }

template <typename T>
constexpr T Clamp(T value, T minVal, T maxVal) {
    return (value < minVal) ? minVal : ((value > maxVal) ? maxVal : value);
}

struct Vec2 {
    f32 x = 0.0f;
    f32 y = 0.0f;

    constexpr Vec2() = default;
    constexpr Vec2(f32 x_, f32 y_) : x(x_), y(y_) {}

    constexpr Vec2 operator+(const Vec2& r) const { return {x + r.x, y + r.y}; }
    constexpr Vec2 operator-(const Vec2& r) const { return {x - r.x, y - r.y}; }
    constexpr Vec2 operator*(f32 s) const { return {x * s, y * s}; }
    constexpr Vec2 operator/(f32 s) const { return {x / s, y / s}; }
    constexpr Vec2 operator-() const { return {-x, -y}; }

    Vec2& operator+=(const Vec2& r) { x += r.x; y += r.y; return *this; }
    Vec2& operator-=(const Vec2& r) { x -= r.x; y -= r.y; return *this; }
    Vec2& operator*=(f32 s) { x *= s; y *= s; return *this; }

    constexpr f32 LengthSq() const { return x * x + y * y; }
    f32 Length() const { return std::sqrt(LengthSq()); }
    Vec2 Normalized() const {
        const f32 len = Length();
        if (len > 1e-6f) {
            const f32 inv = 1.0f / len;
            return {x * inv, y * inv};
        }
        return {0.0f, 0.0f};
    }

    static constexpr f32 Dot(const Vec2& a, const Vec2& b) {
        return a.x * b.x + a.y * b.y;
    }
};

constexpr Vec2 operator*(f32 s, const Vec2& v) { return {v.x * s, v.y * s}; }

struct Vec3 {
    f32 x = 0.0f;
    f32 y = 0.0f;
    f32 z = 0.0f;

    constexpr Vec3() = default;
    constexpr Vec3(f32 x_, f32 y_, f32 z_) : x(x_), y(y_), z(z_) {}

    constexpr Vec3 operator+(const Vec3& r) const { return {x + r.x, y + r.y, z + r.z}; }
    constexpr Vec3 operator-(const Vec3& r) const { return {x - r.x, y - r.y, z - r.z}; }
    constexpr Vec3 operator*(f32 s) const { return {x * s, y * s, z * s}; }
    constexpr Vec3 operator*(const Vec3& r) const { return {x * r.x, y * r.y, z * r.z}; }
    constexpr Vec3 operator/(f32 s) const { return {x / s, y / s, z / s}; }
    constexpr Vec3 operator-() const { return {-x, -y, -z}; }

    Vec3& operator+=(const Vec3& r) { x += r.x; y += r.y; z += r.z; return *this; }
    Vec3& operator-=(const Vec3& r) { x -= r.x; y -= r.y; z -= r.z; return *this; }
    Vec3& operator*=(f32 s) { x *= s; y *= s; z *= s; return *this; }
    Vec3& operator/=(f32 s) { x /= s; y /= s; z /= s; return *this; }

    constexpr f32 LengthSq() const { return x * x + y * y + z * z; }
    f32 Length() const { return std::sqrt(LengthSq()); }
    Vec3 Normalized() const {
        const f32 len = Length();
        if (len > 1e-6f) {
            const f32 inv = 1.0f / len;
            return {x * inv, y * inv, z * inv};
        }
        return {0.0f, 0.0f, 0.0f};
    }

    static constexpr f32 Dot(const Vec3& a, const Vec3& b) {
        return a.x * b.x + a.y * b.y + a.z * b.z;
    }

    static constexpr Vec3 Cross(const Vec3& a, const Vec3& b) {
        return {
            a.y * b.z - a.z * b.y,
            a.z * b.x - a.x * b.z,
            a.x * b.y - a.y * b.x
        };
    }
};

constexpr Vec3 operator*(f32 s, const Vec3& v) { return {v.x * s, v.y * s, v.z * s}; }

struct Vec4 {
    f32 x = 0.0f;
    f32 y = 0.0f;
    f32 z = 0.0f;
    f32 w = 0.0f;

    constexpr Vec4() = default;
    constexpr Vec4(f32 x_, f32 y_, f32 z_, f32 w_) : x(x_), y(y_), z(z_), w(w_) {}

    constexpr Vec4 operator+(const Vec4& r) const { return {x + r.x, y + r.y, z + r.z, w + r.w}; }
    constexpr Vec4 operator-(const Vec4& r) const { return {x - r.x, y - r.y, z - r.z, w - r.w}; }
    constexpr Vec4 operator*(f32 s) const { return {x * s, y * s, z * s, w * s}; }
    constexpr Vec4 operator/(f32 s) const { return {x / s, y / s, z / s, w / s}; }
    constexpr Vec4 operator-() const { return {-x, -y, -z, -w}; }

    Vec4& operator+=(const Vec4& r) { x += r.x; y += r.y; z += r.z; w += r.w; return *this; }
    Vec4& operator-=(const Vec4& r) { x -= r.x; y -= r.y; z -= r.z; w -= r.w; return *this; }
    Vec4& operator*=(f32 s) { x *= s; y *= s; z *= s; w *= s; return *this; }

    constexpr f32 LengthSq() const { return x * x + y * y + z * z + w * w; }
    f32 Length() const { return std::sqrt(LengthSq()); }
};

constexpr Vec4 operator*(f32 s, const Vec4& v) { return {v.x * s, v.y * s, v.z * s, v.w * s}; }

struct Ray {
    Vec3 origin{};
    Vec3 direction{0.0f, 0.0f, -1.0f};
};

inline bool IntersectRayAABB(const Ray& ray, const Vec3& boxMin, const Vec3& boxMax, f32& outDist) {
    f32 tMin = 0.0f;
    f32 tMax = 1e30f;

    auto slab = [&](f32 origin, f32 dir, f32 bMin, f32 bMax) -> bool {
        if (std::fabs(dir) < 1e-6f) {
            return origin >= bMin && origin <= bMax;
        }
        const f32 invD = 1.0f / dir;
        f32 t0 = (bMin - origin) * invD;
        f32 t1 = (bMax - origin) * invD;
        if (t0 > t1) std::swap(t0, t1);
        tMin = std::max(tMin, t0);
        tMax = std::min(tMax, t1);
        return tMax >= tMin;
    };

    if (!slab(ray.origin.x, ray.direction.x, boxMin.x, boxMax.x)) return false;
    if (!slab(ray.origin.y, ray.direction.y, boxMin.y, boxMax.y)) return false;
    if (!slab(ray.origin.z, ray.direction.z, boxMin.z, boxMax.z)) return false;

    outDist = tMin;
    return true;
}

inline bool IntersectRaySphere(const Ray& ray, const Vec3& center, f32 radius, f32& outDist) {
    const Vec3 oc = ray.origin - center;
    const f32 a = Vec3::Dot(ray.direction, ray.direction);
    if (a < 1e-8f) return false;
    const f32 b = Vec3::Dot(oc, ray.direction);
    const f32 c = Vec3::Dot(oc, oc) - radius * radius;
    const f32 disc = b * b - a * c;
    if (disc < 0.0f) return false;
    const f32 sqrtD = std::sqrt(disc);
    f32 t = (-b - sqrtD) / a;
    if (t < 0.0f) {
        t = (-b + sqrtD) / a;
        if (t < 0.0f) return false;
    }
    outDist = t;
    return true;
}

} // namespace asta
