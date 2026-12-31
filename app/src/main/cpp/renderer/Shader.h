#pragma once

#include "core/Types.h"
#include "math/Mat4.h"
#include "math/Vec.h"
#include <GLES3/gl3.h>
#include <string>
#include <unordered_map>

namespace asta {

// RAII OpenGL ES 3.0 Shader Program wrapper with cached uniform lookups.
class Shader {
public:
    Shader() = default;
    ~Shader();

    Shader(const Shader&) = delete;
    Shader& operator=(const Shader&) = delete;

    Shader(Shader&& other) noexcept;
    Shader& operator=(Shader&& other) noexcept;

    bool CompileFromSource(const char* vertexSrc, const char* fragmentSrc, const char* debugName);
    void Destroy();

    void Bind() const;
    static void Unbind();

    bool IsValid() const { return m_programId != 0; }
    GLuint GetProgramId() const { return m_programId; }

    void SetInt(const char* name, i32 value);
    void SetFloat(const char* name, f32 value);
    void SetVec3(const char* name, const Vec3& value);
    void SetVec4(const char* name, const Vec4& value);
    void SetMat4(const char* name, const Mat4& value);
    void SetMat4Array(const char* name, const Mat4* matrices, i32 count);

private:
    GLuint CompileStage(GLenum stageType, const char* source, const char* debugName);
    GLint GetUniformLocation(const char* name);

    GLuint m_programId = 0;
    std::string m_debugName;
    std::unordered_map<std::string, GLint> m_uniformCache;
};

} // namespace asta
