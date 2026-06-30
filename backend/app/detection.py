"""Python mirror of the Kotlin RuleBasedDetector, used only by the test/tuning
harness (POST /api/simulate).

The Kotlin detector in android-sdk is the source of truth that actually ships on
the phone. This mirror exists so thresholds can be tuned visually in a browser
without an Android device. Keep the constants and logic here in sync with
android-sdk/.../detection/RuleBasedDetector.kt — if they drift, the tuner lies.
"""

from dataclasses import dataclass
from typing import List, Optional


@dataclass
class Thresholds:
    accel_spike: float = 25.0          # m/s^2, impact spike
    tilt_change: float = 45.0          # degrees between consecutive samples
    stillness_speed: float = 1.0       # m/s below which we count "still"
    stillness_samples: int = 5         # trailing still samples required


@dataclass
class SensorWindow:
    acceleration_magnitude: List[float]
    tilt_angle: List[float]
    speed: List[float]


def _find_accel_spike(accel: List[float], t: Thresholds) -> Optional[int]:
    for i, v in enumerate(accel):
        if v >= t.accel_spike:
            return i
    return None


def _abrupt_tilt_change_after(tilt: List[float], from_index: int, t: Thresholds) -> bool:
    for i in range(from_index, len(tilt) - 1):
        if abs(tilt[i + 1] - tilt[i]) >= t.tilt_change:
            return True
    return False


def _trailing_stillness(speed: List[float], from_index: int, t: Thresholds) -> bool:
    trailing = speed[from_index:][-t.stillness_samples:]
    if len(trailing) < t.stillness_samples:
        return False
    return all(v <= t.stillness_speed for v in trailing)


def replay_stream(
    accel: List[float],
    tilt: List[float],
    speed: List[float],
    t: Thresholds,
    window_size: int,
    step: Optional[int] = None,
) -> List[dict]:
    """Slides the detector across a recorded sensor stream and returns one result
    per window. step defaults to window_size (non-overlapping), which mirrors how
    the on-device SensorReader emits windows; a smaller step gives finer-grained
    analysis when tuning against a recorded log."""
    step = step or window_size
    n = min(len(accel), len(tilt), len(speed))
    windows: List[dict] = []
    i = 0
    while i + window_size <= n:
        window = SensorWindow(
            acceleration_magnitude=accel[i : i + window_size],
            tilt_angle=tilt[i : i + window_size],
            speed=speed[i : i + window_size],
        )
        result = evaluate_window(window, t)
        windows.append(
            {
                "start": i,
                "end": i + window_size - 1,
                "fired": result["fired"],
                "stages": result["stages"],
            }
        )
        i += step
    return windows


def evaluate_window(window: SensorWindow, t: Thresholds) -> dict:
    """Returns a stage-by-stage breakdown so the UI can show *why* it did or
    didn't fire, not just a boolean."""
    spike_index = _find_accel_spike(window.acceleration_magnitude, t)
    spike_ok = spike_index is not None

    tilt_ok = spike_ok and _abrupt_tilt_change_after(window.tilt_angle, spike_index, t)
    stillness_ok = tilt_ok and _trailing_stillness(window.speed, spike_index, t)

    fired = bool(spike_ok and tilt_ok and stillness_ok)

    return {
        "fired": fired,
        "stages": [
            {
                "name": "Acceleration spike",
                "passed": spike_ok,
                "detail": (
                    f"peak hit at sample {spike_index} "
                    f"(>= {t.accel_spike} m/s^2)"
                    if spike_ok
                    else f"no sample reached {t.accel_spike} m/s^2"
                ),
            },
            {
                "name": "Abrupt tilt change",
                "passed": tilt_ok,
                "detail": (
                    f">= {t.tilt_change} deg change after the spike"
                    if tilt_ok
                    else "no abrupt tilt change after the spike (bike stayed upright)"
                ),
            },
            {
                "name": "Trailing stillness",
                "passed": stillness_ok,
                "detail": (
                    f"last {t.stillness_samples} readings all <= "
                    f"{t.stillness_speed * 3.6:.1f} km/h"
                    if stillness_ok
                    else "rider/bike kept moving — not a downed-and-still pattern"
                ),
            },
        ],
    }
