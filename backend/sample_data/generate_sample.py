"""Generates a synthetic but realistic-shaped ride log with one crash embedded,
so the log-replay tuner has something to chew on out of the box.

Run: python backend/sample_data/generate_sample.py
Writes: backend/sample_data/ride_with_crash.csv

This is a stand-in until real pilot sensor logs exist (see docs/build-context.md
section 5, cold-start data plan). Do not tune production thresholds against this
file — it is hand-shaped, not measured.
"""

import csv
import math
import random
from pathlib import Path

random.seed(42)

SAMPLE_HZ = 16          # ~60ms sampling, matches SensorReader's SENSOR_DELAY_UI
DURATION_S = 15
CRASH_AT_S = 8.0        # when the impact happens

OUT = Path(__file__).parent / "ride_with_crash.csv"


def main() -> None:
    rows = []
    n = SAMPLE_HZ * DURATION_S
    crash_idx = int(CRASH_AT_S * SAMPLE_HZ)

    for i in range(n):
        t = i / SAMPLE_HZ
        if i < crash_idx:
            # normal riding: accel hovers near gravity, gentle tilt, ~6-9 m/s
            accel = 9.8 + random.uniform(-1.2, 1.2)
            tilt = 5 * math.sin(i / 6.0) + random.uniform(-2, 2)
            speed = 7.5 + 1.5 * math.sin(i / 20.0) + random.uniform(-0.4, 0.4)
        elif i == crash_idx:
            # impact spike
            accel = 33.0
            tilt = 12.0
            speed = 6.0
        elif i == crash_idx + 1:
            # bike goes down: abrupt tilt change
            accel = 14.0
            tilt = 82.0
            speed = 1.5
        else:
            # downed and still
            accel = 9.8 + random.uniform(-0.3, 0.3)
            tilt = 80.0 + random.uniform(-2, 2)
            speed = max(0.0, random.uniform(-0.1, 0.4))

        rows.append((round(t, 3), round(accel, 3), round(tilt, 3), round(max(0.0, speed), 3)))

    with OUT.open("w", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(["timestamp", "accel_magnitude", "tilt_angle", "speed"])
        writer.writerows(rows)

    print(f"wrote {len(rows)} samples to {OUT}")


if __name__ == "__main__":
    main()
