"""Shared parsing for sensor-log CSVs, used by both the ad-hoc replay endpoint and
the device log-upload endpoint. Header names are flexible (see the alias sets)."""

import csv
import io
from typing import List, Optional, Tuple

_ACCEL_ALIASES = {"accel_magnitude", "acceleration_magnitude", "accel", "accel_mag", "a"}
_TILT_ALIASES = {"tilt_angle", "tilt", "tilt_deg"}
_SPEED_ALIASES = {"speed", "spd", "v"}
_TIME_ALIASES = {"timestamp", "time", "t", "ts"}


class CsvParseError(ValueError):
    """Raised when a sensor-log CSV can't be parsed; message is user-facing."""


def _pick(fieldnames: List[str], aliases: set) -> Optional[str]:
    for name in fieldnames:
        if name.strip().lower() in aliases:
            return name
    return None


def parse_sensor_csv(text: str) -> Tuple[List[float], List[float], List[float], List[float]]:
    """Returns (accel, tilt, speed, times). times falls back to row index when the
    CSV has no timestamp column. Raises CsvParseError with a readable message."""
    reader = csv.DictReader(io.StringIO(text))
    if not reader.fieldnames:
        raise CsvParseError("CSV has no header row")

    accel_col = _pick(reader.fieldnames, _ACCEL_ALIASES)
    tilt_col = _pick(reader.fieldnames, _TILT_ALIASES)
    speed_col = _pick(reader.fieldnames, _SPEED_ALIASES)
    time_col = _pick(reader.fieldnames, _TIME_ALIASES)

    missing = [
        label
        for label, col in (("acceleration", accel_col), ("tilt", tilt_col), ("speed", speed_col))
        if col is None
    ]
    if missing:
        raise CsvParseError(
            f"CSV missing column(s) for: {', '.join(missing)}. Found: {reader.fieldnames}"
        )

    accel: List[float] = []
    tilt: List[float] = []
    speed: List[float] = []
    times: List[float] = []
    for idx, row in enumerate(reader):
        try:
            accel.append(float(row[accel_col]))
            tilt.append(float(row[tilt_col]))
            speed.append(float(row[speed_col]))
            times.append(float(row[time_col]) if time_col and row.get(time_col) else float(idx))
        except (ValueError, TypeError):
            raise CsvParseError(f"Non-numeric value in row {idx + 2}")

    if not accel:
        raise CsvParseError("CSV has a header but no data rows")

    return accel, tilt, speed, times
