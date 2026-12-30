#include "core/Timer.h"
#include <algorithm>

namespace asta {

Timer::Timer() {
    Reset();
}

void Timer::Reset() {
    const TimePoint now = Clock::now();
    m_startTime = now;
    m_lastFrameTime = now;
    m_fpsSampleStart = now;
    m_deltaTime = 0.0f;
    m_rawFrameTimeMs = 0.0f;
    m_elapsedTime = 0.0f;
    m_fpsFrameCounter = 0;
}

void Timer::Tick() {
    const TimePoint now = Clock::now();
    const std::chrono::duration<f32> dtDuration = now - m_lastFrameTime;
    const std::chrono::duration<f32> elapsedDuration = now - m_startTime;

    m_lastFrameTime = now;
    const f32 rawDt = std::max(0.0f, dtDuration.count());
    m_rawFrameTimeMs = rawDt * 1000.0f;
    m_deltaTime = std::min(rawDt, kMaxDeltaTime);
    m_elapsedTime = elapsedDuration.count();
    ++m_frameIndex;
    ++m_fpsFrameCounter;

    // Sample FPS every 250ms for stable, responsive HUD telemetry without jitter.
    const std::chrono::duration<f32> sampleWindow = now - m_fpsSampleStart;
    if (sampleWindow.count() >= 0.25f) {
        const f32 measuredFps = static_cast<f32>(m_fpsFrameCounter) / sampleWindow.count();
        if (m_smoothedFps <= 0.01f) {
            m_smoothedFps = measuredFps;
        } else {
            m_smoothedFps = m_smoothedFps * 0.65f + measuredFps * 0.35f;
        }
        m_fpsFrameCounter = 0;
        m_fpsSampleStart = now;
    }
}

} // namespace asta
