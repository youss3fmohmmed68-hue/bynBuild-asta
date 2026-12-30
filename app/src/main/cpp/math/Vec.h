#pragma once

#include "core/Types.h"
#include <algorithm>
#include <cmath>

namespace asta {

struct Vec2 {
    f32 x = 0.0f;
    f32 y = 0.0f;

    constexpr Vec2() = default;
    constexpr Vec2(f32 xVal, f32 yVal) : x(xVal), y(yVal) {}

    Vec2 operator+(const Vec2& rhs) const { return {x + rhs.x, y + rhs.y}; }
    Vec2 operator-(const Vec2& rhs) const { return {x - rhs.x, y - rhs.y}; }
    Vec2 operator*(f32 scalar) const { return {x * scalar, y * scalar}; }
};

struct Vec3 {
    f32 x = 0.0f;
    f32 y = 0.0f;
    f32 z = 0.0f;

    constexpr Vec3() = default;
    constexpr Vec3(f32 xVal, f32 yVal, f32 zVal) : x(xVal), y(yVal), z(zVal) {}

    Vec3 operator+(const Vec3& rhs) const { return {x + rhs.x, y + rhs.y, z + rhs.z}; }
    Vec3 operator-(const Vec3& rhs) const { return {x - rhs.x, y - rhs.y, z - rhs.z}; }
    Vec3 operator-() const { return {-x, -y, -z}; }
    Vec3 operator*(f32 scalar) const { return {x * scalar, y * scalar, z * scalar}; }
    Vec3 operator*(const Vec3& rhs) const { return {x * rhs.x, y * rhs.y, z * rhs.z}; }

    Vec3& operator+=(const Vec3& rhs) {
        x += rhs.x;
        y += rhs.y;
        z += rhs.z;
        return *this;
    }

    static f32 Dot(const Vec3& a, const Vec3& b) {
        return a.x * b.x + a.y * b.y + a.z * b.z;
    }

    static Vec3 Cross(const Vec3& a, const Vec3& b) {
        return {
            a.y * b.z - a.z * b.y,
            a.z * b.x - a.x * b.z,
            a.x * b.y - a.y * b.x
        };
    }

    f32 LengthSq() const { return x * x + y * y + z * z; }
    f32 Length() const { return std::sqrt(LengthSq()); }

    Vec3 Normalized() const {
        const f32 len = Length();
        if (len <= 1e-6f) {
            return {0.0f, 0.0f, 0.0f};
        }
        const f32 invLen = 1.0f / len;
        return {x * invLen, y * invLen, z * invLen};
    }
};

struct Vec4 {
    f32 x = 0.0f;
    f32 y = 0.0f;
    f32 z = 0.0f;
    f32 w = 1.0f;

    constexpr Vec4() = default;
    constexpr Vec4(f32 xVal, f32 yVal, f32 zVal, f32 wVal)
        : x(xVal), y(yVal), z(zVal), w(wVal) {}
    constexpr Vec4(const Vec3& v, f32 wVal) : x(v.x), y(v.y), z(v.z), w(wVal) {}
};

struct Ray {
    Vec3 origin{};
    Vec3 direction{0.0f, 0.0f, -1.0f};
};

inline constexpr f32 kPi = 3.14159265358979323846f;
inline constexpr f32 kDegToRad = kPi / 180.0f;
inline constexpr f32 kRadToDeg = 180.0f / kPi;

inline f32 Radians(f32 degrees) { return degrees * kDegToRad; }
inline f32 Degrees(f32 radians) { return radians * kRadToDeg; }

inline f32 Clamp(f32 value, f32 minVal, f32 maxVal) {
    return std::max(minVal, std::min(value, maxVal));
}

inline bool IntersectRaySphere(const Ray& ray, const Vec3& center, f32 radius, f32& outDist) {
    const Vec3 oc = ray.origin - center;
    const f32 b = Vec3::Dot(oc, ray.direction);
    const f32 c = Vec3::Dot(oc, oc) - radius * radius;
    const f32 disc = b * b - c;
    if (disc < 0.0f) return false;
    const f32 sqrtD = std::sqrt(disc);
    f32 t = -b - sqrtD;
    if (t < 0.0f) {
        t = -b + sqrtD;
    }
    if (t < 0.0f) return false;
    outDist = t;
    return true;
}

inline bool IntersectRayAABB(const Ray& ray, const Vec3& minB, const Vec3& maxB, f32& outDist) {
    f32 tMin = 0.0f;
    f32 tMax = 1e9f;
    const f32 orig[3] = {ray.origin.x, ray.origin.y, ray.origin.z};
    const f32 dir[3]  = {ray.direction.x, ray.direction.y, ray.direction.z};
    const f32 bMin[3] = {minB.x, minB.y, minB.z};
    const f32 bMax[3] = {maxB.x, maxB.y, maxB.z};

    for (i32 i = 0; i < 3; ++i) {
        if (std::fabs(dir[i]) < 1e-6f) {
            if (orig[i] < bMin[i] || orig[i] > bMax[i]) return false;
        } else {
            f32 invD = 1.0f / dir[i];
            f32 t0 = (bMin[i] - orig[i]) * invD;
            f32 t1 = (bMax[i] - orig[i]) * invD;
            if (t0 > t1) std::swap(t0, t1);
            tMin = std::max(tMin, t0);
            tMax = std::min(tMax, t1);
            if (tMax < tMin) return false;
        }
    }
    outDist = tMin;
    return true;
}

} // namespace asta
