#pragma once

#include "math/Mat4.h"
#include "math/Vec.h"

namespace asta {

struct Transform {
    Vec3 position{0.0f, 0.0f, 0.0f};
    Vec3 rotationDeg{0.0f, 0.0f, 0.0f};
    Vec3 scale{1.0f, 1.0f, 1.0f};

    Mat4 GetModelMatrix() const {
        const Mat4 t = Mat4::Translate(position);
        const Mat4 rx = Mat4::RotateX(Radians(rotationDeg.x));
        const Mat4 ry = Mat4::RotateY(Radians(rotationDeg.y));
        const Mat4 rz = Mat4::RotateZ(Radians(rotationDeg.z));
        const Mat4 s = Mat4::Scale(scale);
        return t * ry * rx * rz * s;
    }
};

} // namespace asta
