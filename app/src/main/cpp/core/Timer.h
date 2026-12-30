#pragma once

#include "core/Types.h"
#include <chrono>

namespace asta {

class Timer {
public:
    Timer();

    // Resets the internal clock baseline (call on startup or resume).
    void Reset();

    // Advances the clock, updates delta time (clamped for stability), and computes smoothed FPS.
    void Tick();

    f32 GetDeltaTime() const { return m_deltaTime; }
    f32 GetRawFrameTimeMs() const { return m_rawFrameTimeMs; }
    f32 GetElapsedTime() const { return m_elapsedTime; }
    f32 GetSmoothedFps() const { return m_smoothedFps; }
    u64 GetFrameIndex() const { return m_frameIndex; }

private:
    using Clock = std::chrono::steady_clock;
    using TimePoint = Clock::time_point;

    static constexpr f32 kMaxDeltaTime = 0.1f; // Prevent large jumps after pause/resume

    TimePoint m_startTime;
    TimePoint m_lastFrameTime;
    TimePoint m_fpsSampleStart;

    f32 m_deltaTime = 0.016f;
    f32 m_rawFrameTimeMs = 16.67f;
    f32 m_elapsedTime = 0.0f;
    f32 m_smoothedFps = 0.0f;
    u32 m_fpsFrameCounter = 0;
    u64 m_frameIndex = 0;
};

} // namespace asta
