#pragma once

#include "vehicle/VehicleTypes.h"

namespace asta {

// Decoupled input controller translating raw Touch / Keyboard commands into smooth driving controls.
class VehicleController {
public:
    void SetTargetVehicleId(u32 entityId) { m_targetVehicleId = entityId; }
    u32 GetTargetVehicleId() const { return m_targetVehicleId; }

    void SetTouchInput(f32 throttle, f32 brakeOrReverse, f32 steer, bool handbrake);
    void SetKeyboardState(bool forward, bool backward, bool left, bool right, bool handbrake);
    void ClearInput();

    // Advances smoothed steering/throttle ramps without modifying vehicle physics directly.
    void Update(f32 dt);

    const VehicleInputCommand& GetSmoothedCommand() const { return m_smoothed; }
    const VehicleInputCommand& GetRawCommand() const { return m_touchCmd; }

private:
    u32 m_targetVehicleId = 0;
    VehicleInputCommand m_touchCmd{};
    VehicleInputCommand m_keyCmd{};
    VehicleInputCommand m_smoothed{};
};

} // namespace asta
