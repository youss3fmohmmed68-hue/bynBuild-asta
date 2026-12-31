#include "renderer/ShadowMap.h"
#include "core/Log.h"
#include <EGL/egl.h>

namespace asta {

ShadowMap::~ShadowMap() {
    Destroy();
}

bool ShadowMap::Initialize(i32 resolution) {
    Destroy();
    if (resolution <= 0) {
        m_resolution = 0;
        return true; // Disabled cleanly
    }
    if (eglGetCurrentContext() == EGL_NO_CONTEXT) {
        ASTA_LOGE("ShadowMap::Initialize skipped: no current EGL context.");
        return false;
    }

    glGenFramebuffers(1, &m_fbo);
    glGenTextures(1, &m_depthTexture);

    glBindTexture(GL_TEXTURE_2D, m_depthTexture);
    glTexImage2D(
        GL_TEXTURE_2D,
        0,
        GL_DEPTH_COMPONENT24,
        resolution,
        resolution,
        0,
        GL_DEPTH_COMPONENT,
        GL_UNSIGNED_INT,
        nullptr
    );

    m_depthBits = 24;
    // Fallback to 16-bit depth texture if a GPU rejects DEPTH_COMPONENT24
    if (glGetError() != GL_NO_ERROR) {
        m_depthBits = 16;
        glTexImage2D(
            GL_TEXTURE_2D,
            0,
            GL_DEPTH_COMPONENT16,
            resolution,
            resolution,
            0,
            GL_DEPTH_COMPONENT,
            GL_UNSIGNED_SHORT,
            nullptr
        );
    }

    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    // Use standard depth reads so software PCF filtering runs predictably across all GLES 3.0 GPUs.
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_MODE, GL_NONE);

    glBindFramebuffer(GL_FRAMEBUFFER, m_fbo);
    glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, m_depthTexture, 0);

    const GLenum noDrawBuffer = GL_NONE;
    glDrawBuffers(1, &noDrawBuffer);
    glReadBuffer(GL_NONE);

    const GLenum status = glCheckFramebufferStatus(GL_FRAMEBUFFER);
    glBindFramebuffer(GL_FRAMEBUFFER, 0);
    glBindTexture(GL_TEXTURE_2D, 0);

    if (status != GL_FRAMEBUFFER_COMPLETE) {
        ASTA_LOGE("ShadowMap FBO incomplete (status=0x%x, res=%d)", status, resolution);
        Destroy();
        return false;
    }

    m_resolution = resolution;
    ASTA_LOGI("ShadowMap initialized at %dx%d", m_resolution, m_resolution);
    return true;
}

void ShadowMap::Resize(i32 resolution) {
    if (resolution == m_resolution && (resolution == 0 || IsValid())) {
        return;
    }
    Initialize(resolution);
}

void ShadowMap::Destroy() {
    const bool hasCtx = (eglGetCurrentContext() != EGL_NO_CONTEXT);
    if (m_fbo != 0) {
        if (hasCtx) {
            glDeleteFramebuffers(1, &m_fbo);
        }
        m_fbo = 0;
    }
    if (m_depthTexture != 0) {
        if (hasCtx) {
            glDeleteTextures(1, &m_depthTexture);
        }
        m_depthTexture = 0;
    }
    m_resolution = 0;
    m_depthBits = 24;
}

u64 ShadowMap::GetGpuBytes() const {
    if (!IsValid()) return 0;
    const u64 bytesPerTexel = (m_depthBits >= 24) ? 4ULL : 2ULL;
    return static_cast<u64>(m_resolution) * static_cast<u64>(m_resolution) * bytesPerTexel;
}

void ShadowMap::BeginPass() const {
    if (!IsValid()) return;
    glBindFramebuffer(GL_FRAMEBUFFER, m_fbo);
    glViewport(0, 0, m_resolution, m_resolution);
    glClear(GL_DEPTH_BUFFER_BIT);
    glEnable(GL_DEPTH_TEST);
    glDepthMask(GL_TRUE);
    glEnable(GL_POLYGON_OFFSET_FILL);
    glPolygonOffset(2.5f, 4.0f);
    glCullFace(GL_FRONT); // Reduces shadow acne on thin surfaces
}

void ShadowMap::EndPass(i32 restoreWidth, i32 restoreHeight) const {
    if (!IsValid()) return;
    glCullFace(GL_BACK);
    glDisable(GL_POLYGON_OFFSET_FILL);
    glBindFramebuffer(GL_FRAMEBUFFER, 0);
    glViewport(0, 0, restoreWidth, restoreHeight);
}

void ShadowMap::BindDepthTexture(u32 textureUnit) const {
    glActiveTexture(GL_TEXTURE0 + textureUnit);
    glBindTexture(GL_TEXTURE_2D, m_depthTexture);
}

} // namespace asta
