#include "vehicle/VehicleController.h"
#include "math/Vec.h"
#include <cmath>

namespace asta {

void VehicleController::SetTouchInput(f32 throttle, f32 brakeOrReverse, f32 steer, bool handbrake) {
    m_touchCmd.throttle = Clamp(throttle, 0.0f, 1.0f);
    m_touchCmd.brakeOrReverse = Clamp(brakeOrReverse, 0.0f, 1.0f);
    m_touchCmd.steer = Clamp(steer, -1.0f, 1.0f);
    m_touchCmd.handbrake = handbrake;
}

void VehicleController::SetKeyboardState(bool forward, bool backward, bool left, bool right, bool handbrake) {
    m_keyCmd.throttle = forward ? 1.0f : 0.0f;
    m_keyCmd.brakeOrReverse = backward ? 1.0f : 0.0f;
    f32 s = 0.0f;
    if (left) s -= 1.0f;
    if (right) s += 1.0f;
    m_keyCmd.steer = s;
    m_keyCmd.handbrake = handbrake;
}

void VehicleController::ClearInput() {
    m_touchCmd = {};
    m_keyCmd = {};
    m_smoothed = {};
}

void VehicleController::Update(f32 dt) {
    const f32 safeDt = Clamp(dt, 0.0f, 0.1f);

    // Combine touch + keyboard non-destructively so either input source works seamlessly
    const f32 targetThrottle = Clamp(std::max(m_touchCmd.throttle, m_keyCmd.throttle), 0.0f, 1.0f);
    const f32 targetBrake = Clamp(std::max(m_touchCmd.brakeOrReverse, m_keyCmd.brakeOrReverse), 0.0f, 1.0f);
    const f32 targetSteer = Clamp(
        (std::fabs(m_keyCmd.steer) > 0.05f) ? m_keyCmd.steer : m_touchCmd.steer,
        -1.0f, 1.0f
    );
    const bool targetHandbrake = m_touchCmd.handbrake || m_keyCmd.handbrake;

    // Smooth steering slew & brisk center-return
    const f32 steerRate = (std::fabs(targetSteer) > 0.05f) ? 4.8f : 7.5f;
    const f32 steerStep = steerRate * safeDt;
    if (m_smoothed.steer < targetSteer) {
        m_smoothed.steer = std::min(targetSteer, m_smoothed.steer + steerStep);
    } else if (m_smoothed.steer > targetSteer) {
        m_smoothed.steer = std::max(targetSteer, m_smoothed.steer - steerStep);
    }

    // Crisp pedal response with slight smoothing to prevent step discontinuities
    const f32 pedalBlend = Clamp(14.0f * safeDt, 0.0f, 1.0f);
    m_smoothed.throttle += (targetThrottle - m_smoothed.throttle) * pedalBlend;
    m_smoothed.brakeOrReverse += (targetBrake - m_smoothed.brakeOrReverse) * pedalBlend;
    m_smoothed.handbrake = targetHandbrake;
}

} // namespace asta
