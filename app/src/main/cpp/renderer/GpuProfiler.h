#pragma once

#include <chrono>
#include <cstring>
#include <EGL/egl.h>
#include <GLES3/gl3.h>
#include "../core/Types.h"

namespace asta {

#ifndef GL_TIME_ELAPSED_EXT
#define GL_TIME_ELAPSED_EXT 0x88BF
#endif
#ifndef GL_GPU_DISJOINT_EXT
#define GL_GPU_DISJOINT_EXT 0x8FBB
#endif
#ifndef GL_QUERY_RESULT_EXT
#define GL_QUERY_RESULT_EXT 0x8866
#endif
#ifndef GL_QUERY_RESULT_AVAILABLE_EXT
#define GL_QUERY_RESULT_AVAILABLE_EXT 0x8867
#endif

// Measures real CPU frame time and optional real GPU elapsed time via GL_EXT_disjoint_timer_query.
// Never reports fake GPU times: returns -1.0f when the extension is unavailable or disjointed.
class GpuProfiler {
public:
    GpuProfiler() = default;
    ~GpuProfiler() { Destroy(); }

    void Initialize() {
        Destroy();
        m_gpuSupported = false;
        m_lastGpuMs = -1.0f;
        m_writeIdx = 0;
        m_primed[0] = false;
        m_primed[1] = false;

        if (eglGetCurrentContext() == EGL_NO_CONTEXT) return;
        const char* exts = reinterpret_cast<const char*>(glGetString(GL_EXTENSIONS));
        if (exts == nullptr) return;
        const bool hasExt = (std::strstr(exts, "GL_EXT_disjoint_timer_query") != nullptr);
        if (!hasExt) return;

        m_genQueries = reinterpret_cast<GenQueriesFn>(eglGetProcAddress("glGenQueriesEXT"));
        m_deleteQueries = reinterpret_cast<DeleteQueriesFn>(eglGetProcAddress("glDeleteQueriesEXT"));
        m_beginQuery = reinterpret_cast<BeginQueryFn>(eglGetProcAddress("glBeginQueryEXT"));
        m_endQuery = reinterpret_cast<EndQueryFn>(eglGetProcAddress("glEndQueryEXT"));
        m_getQueryObjectuiv = reinterpret_cast<GetQueryObjectuivFn>(eglGetProcAddress("glGetQueryObjectuivEXT"));
        m_getQueryObjectui64v = reinterpret_cast<GetQueryObjectui64vFn>(eglGetProcAddress("glGetQueryObjectui64vEXT"));

        if (!m_genQueries || !m_deleteQueries || !m_beginQuery || !m_endQuery ||
            !m_getQueryObjectuiv || !m_getQueryObjectui64v) {
            // Fall back to GLES3 core query funcs where exported.
            return;
        }

        m_genQueries(2, m_queries);
        if (m_queries[0] != 0 && m_queries[1] != 0) {
            m_gpuSupported = true;
        }
    }

    void Destroy() {
        if (m_gpuSupported && m_deleteQueries != nullptr &&
            (m_queries[0] != 0 || m_queries[1] != 0) &&
            eglGetCurrentContext() != EGL_NO_CONTEXT) {
            m_deleteQueries(2, m_queries);
        }
        m_queries[0] = 0;
        m_queries[1] = 0;
        m_primed[0] = false;
        m_primed[1] = false;
        m_gpuSupported = false;
        m_lastGpuMs = -1.0f;
        m_activeGpuQuery = false;
    }

    void BeginFrame() {
        m_cpuStart = std::chrono::steady_clock::now();

        if (!m_gpuSupported || eglGetCurrentContext() == EGL_NO_CONTEXT) {
            m_lastGpuMs = -1.0f;
            return;
        }

        // Poll previous frame's query non-blockingly.
        const int readIdx = 1 - m_writeIdx;
        if (m_primed[readIdx]) {
            GLuint available = 0;
            m_getQueryObjectuiv(m_queries[readIdx], GL_QUERY_RESULT_AVAILABLE_EXT, &available);
            if (available != 0) {
                GLint disjoint = 0;
                glGetIntegerv(GL_GPU_DISJOINT_EXT, &disjoint);
                if (disjoint == 0) {
                    GLuint64 ns = 0;
                    m_getQueryObjectui64v(m_queries[readIdx], GL_QUERY_RESULT_EXT, &ns);
                    m_lastGpuMs = static_cast<f32>(static_cast<double>(ns) / 1000000.0);
                } else {
                    m_lastGpuMs = -1.0f;
                }
                m_primed[readIdx] = false;
            }
        }

        if (!m_primed[m_writeIdx]) {
            m_beginQuery(GL_TIME_ELAPSED_EXT, m_queries[m_writeIdx]);
            m_activeGpuQuery = true;
        }
    }

    void EndFrame() {
        if (m_gpuSupported && m_activeGpuQuery) {
            if (eglGetCurrentContext() != EGL_NO_CONTEXT) {
                m_endQuery(GL_TIME_ELAPSED_EXT);
                m_primed[m_writeIdx] = true;
                m_writeIdx = 1 - m_writeIdx;
            }
            m_activeGpuQuery = false;
        }

        const auto end = std::chrono::steady_clock::now();
        const std::chrono::duration<double, std::milli> elapsed = end - m_cpuStart;
        m_lastCpuMs = static_cast<f32>(elapsed.count());
    }

    bool IsGpuTimingSupported() const { return m_gpuSupported; }
    f32 GetCpuFrameTimeMs() const { return m_lastCpuMs; }
    f32 GetGpuFrameTimeMs() const { return m_gpuSupported ? m_lastGpuMs : -1.0f; }

private:
    using GenQueriesFn = void (*)(GLsizei, GLuint*);
    using DeleteQueriesFn = void (*)(GLsizei, const GLuint*);
    using BeginQueryFn = void (*)(GLenum, GLuint);
    using EndQueryFn = void (*)(GLenum);
    using GetQueryObjectuivFn = void (*)(GLuint, GLenum, GLuint*);
    using GetQueryObjectui64vFn = void (*)(GLuint, GLenum, GLuint64*);

    GenQueriesFn m_genQueries = nullptr;
    DeleteQueriesFn m_deleteQueries = nullptr;
    BeginQueryFn m_beginQuery = nullptr;
    EndQueryFn m_endQuery = nullptr;
    GetQueryObjectuivFn m_getQueryObjectuiv = nullptr;
    GetQueryObjectui64vFn m_getQueryObjectui64v = nullptr;

    GLuint m_queries[2] = {0, 0};
    bool m_primed[2] = {false, false};
    int m_writeIdx = 0;
    bool m_gpuSupported = false;
    bool m_activeGpuQuery = false;

    std::chrono::steady_clock::time_point m_cpuStart{};
    f32 m_lastCpuMs = 0.0f;
    f32 m_lastGpuMs = -1.0f;
};

} // namespace asta
