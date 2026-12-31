#pragma once

#include "core/Types.h"
#include "math/Mat4.h"
#include <GLES3/gl3.h>

namespace asta {

// OpenGL ES 3.0 Depth-only Framebuffer Object for real-time Directional Shadow Mapping.
class ShadowMap {
public:
    ShadowMap() = default;
    ~ShadowMap();

    ShadowMap(const ShadowMap&) = delete;
    ShadowMap& operator=(const ShadowMap&) = delete;

    bool Initialize(i32 resolution);
    void Resize(i32 resolution);
    void Destroy();

    void BeginPass() const;
    void EndPass(i32 restoreWidth, i32 restoreHeight) const;
    void BindDepthTexture(u32 textureUnit) const;

    bool IsValid() const { return m_fbo != 0 && m_depthTexture != 0 && m_resolution > 0; }
    i32 GetResolution() const { return m_resolution; }
    u64 GetGpuBytes() const;
    const Mat4& GetLightSpaceMatrix() const { return m_lightSpaceMatrix; }
    void SetLightSpaceMatrix(const Mat4& mat) { m_lightSpaceMatrix = mat; }

private:
    GLuint m_fbo = 0;
    GLuint m_depthTexture = 0;
    i32 m_resolution = 0;
    i32 m_depthBits = 24;
    Mat4 m_lightSpaceMatrix = Mat4::Identity();
};

} // namespace asta
