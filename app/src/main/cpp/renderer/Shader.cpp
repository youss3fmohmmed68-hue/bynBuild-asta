#include "renderer/Shader.h"
#include "core/Log.h"
#include <EGL/egl.h>
#include <vector>

namespace asta {

Shader::~Shader() {
    Destroy();
}

Shader::Shader(Shader&& other) noexcept
    : m_programId(other.m_programId),
      m_debugName(std::move(other.m_debugName)),
      m_uniformCache(std::move(other.m_uniformCache)) {
    other.m_programId = 0;
}

Shader& Shader::operator=(Shader&& other) noexcept {
    if (this != &other) {
        Destroy();
        m_programId = other.m_programId;
        m_debugName = std::move(other.m_debugName);
        m_uniformCache = std::move(other.m_uniformCache);
        other.m_programId = 0;
    }
    return *this;
}

GLuint Shader::CompileStage(GLenum stageType, const char* source, const char* debugName) {
    const GLuint shader = glCreateShader(stageType);
    if (shader == 0) {
        ASTA_LOGE("Failed to create shader object for '%s' (type=0x%x)", debugName, stageType);
        return 0;
    }

    glShaderSource(shader, 1, &source, nullptr);
    glCompileShader(shader);

    GLint compileStatus = GL_FALSE;
    glGetShaderiv(shader, GL_COMPILE_STATUS, &compileStatus);
    if (compileStatus == GL_FALSE) {
        GLint logLen = 0;
        glGetShaderiv(shader, GL_INFO_LOG_LENGTH, &logLen);
        std::string infoLog(static_cast<size_t>(logLen > 1 ? logLen : 1), '\0');
        if (logLen > 1) {
            glGetShaderInfoLog(shader, logLen, nullptr, infoLog.data());
        }
        ASTA_LOGE("Shader compile error [%s stage=0x%x]: %s", debugName, stageType, infoLog.c_str());
        glDeleteShader(shader);
        return 0;
    }

    return shader;
}

bool Shader::CompileFromSource(const char* vertexSrc, const char* fragmentSrc, const char* debugName) {
    m_debugName = debugName ? debugName : "UnnamedShader";
    if (eglGetCurrentContext() == EGL_NO_CONTEXT) {
        ASTA_LOGE("Shader '%s' skipped compilation: no current EGL context.", m_debugName.c_str());
        return false;
    }
    Destroy();

    if (!vertexSrc || !fragmentSrc) {
        ASTA_LOGE("Shader '%s' received null source.", m_debugName.c_str());
        return false;
    }

    const GLuint vert = CompileStage(GL_VERTEX_SHADER, vertexSrc, m_debugName.c_str());
    if (vert == 0) {
        return false;
    }

    const GLuint frag = CompileStage(GL_FRAGMENT_SHADER, fragmentSrc, m_debugName.c_str());
    if (frag == 0) {
        glDeleteShader(vert);
        return false;
    }

    const GLuint program = glCreateProgram();
    if (program == 0) {
        ASTA_LOGE("Failed to create GL program for '%s'.", m_debugName.c_str());
        glDeleteShader(vert);
        glDeleteShader(frag);
        return false;
    }

    glAttachShader(program, vert);
    glAttachShader(program, frag);
    glLinkProgram(program);

    // Shader objects can be detached and deleted immediately after linking.
    glDetachShader(program, vert);
    glDetachShader(program, frag);
    glDeleteShader(vert);
    glDeleteShader(frag);

    GLint linkStatus = GL_FALSE;
    glGetProgramiv(program, GL_LINK_STATUS, &linkStatus);
    if (linkStatus == GL_FALSE) {
        GLint logLen = 0;
        glGetProgramiv(program, GL_INFO_LOG_LENGTH, &logLen);
        std::string infoLog(static_cast<size_t>(logLen > 1 ? logLen : 1), '\0');
        if (logLen > 1) {
            glGetProgramInfoLog(program, logLen, nullptr, infoLog.data());
        }
        ASTA_LOGE("Program link error [%s]: %s", m_debugName.c_str(), infoLog.c_str());
        glDeleteProgram(program);
        return false;
    }

    m_programId = program;
    ASTA_LOGI("Compiled and linked shader program '%s' (id=%u)", m_debugName.c_str(), m_programId);
    return true;
}

void Shader::Destroy() {
    if (m_programId != 0) {
        if (eglGetCurrentContext() != EGL_NO_CONTEXT) {
            glDeleteProgram(m_programId);
        }
        m_programId = 0;
    }
    m_uniformCache.clear();
}

void Shader::Bind() const {
    if (m_programId != 0) {
        glUseProgram(m_programId);
    }
}

void Shader::Unbind() {
    if (eglGetCurrentContext() != EGL_NO_CONTEXT) {
        glUseProgram(0);
    }
}

GLint Shader::GetUniformLocation(const char* name) {
    if (m_programId == 0 || !name) {
        return -1;
    }

    const auto it = m_uniformCache.find(name);
    if (it != m_uniformCache.end()) {
        return it->second;
    }

    const GLint location = glGetUniformLocation(m_programId, name);
    m_uniformCache.emplace(name, location);
    return location;
}

void Shader::SetInt(const char* name, i32 value) {
    const GLint loc = GetUniformLocation(name);
    if (loc >= 0) {
        glUniform1i(loc, value);
    }
}

void Shader::SetFloat(const char* name, f32 value) {
    const GLint loc = GetUniformLocation(name);
    if (loc >= 0) {
        glUniform1f(loc, value);
    }
}

void Shader::SetVec3(const char* name, const Vec3& value) {
    const GLint loc = GetUniformLocation(name);
    if (loc >= 0) {
        glUniform3f(loc, value.x, value.y, value.z);
    }
}

void Shader::SetVec4(const char* name, const Vec4& value) {
    const GLint loc = GetUniformLocation(name);
    if (loc >= 0) {
        glUniform4f(loc, value.x, value.y, value.z, value.w);
    }
}

void Shader::SetMat4(const char* name, const Mat4& value) {
    const GLint loc = GetUniformLocation(name);
    if (loc >= 0) {
        glUniformMatrix4fv(loc, 1, GL_FALSE, value.Data());
    }
}

void Shader::SetMat4Array(const char* name, const Mat4* matrices, i32 count) {
    if (!matrices || count <= 0) return;
    const GLint loc = GetUniformLocation(name);
    if (loc >= 0) {
        glUniformMatrix4fv(loc, static_cast<GLsizei>(count), GL_FALSE, matrices[0].Data());
    }
}

} // namespace asta
