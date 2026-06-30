from fastapi import APIRouter, File, Form, HTTPException, UploadFile

from app.csv_log import CsvParseError, parse_sensor_csv
from app.detection import Thresholds, replay_stream

router = APIRouter()


@router.post("/replay")
async def replay(
    file: UploadFile = File(...),
    window_size: int = Form(50),
    accel_spike: float = Form(25.0),
    tilt_change: float = Form(45.0),
    stillness_speed: float = Form(1.0),
    stillness_samples: int = Form(5),
):
    """Runs a recorded sensor-log CSV through the detector window-by-window so
    thresholds can be tuned against real ride data."""
    raw = await file.read()
    try:
        text = raw.decode("utf-8-sig")
    except UnicodeDecodeError:
        raise HTTPException(status_code=400, detail="File is not valid UTF-8 text")

    try:
        accel, tilt, speed, times = parse_sensor_csv(text)
    except CsvParseError as e:
        raise HTTPException(status_code=400, detail=str(e))

    thresholds = Thresholds(
        accel_spike=accel_spike,
        tilt_change=tilt_change,
        stillness_speed=stillness_speed,
        stillness_samples=stillness_samples,
    )
    windows = replay_stream(accel, tilt, speed, thresholds, window_size=window_size)

    samples = [
        {"t": times[i], "accel": accel[i], "tilt": tilt[i], "speed": speed[i]}
        for i in range(len(accel))
    ]
    return {
        "filename": file.filename,
        "sample_count": len(accel),
        "window_size": window_size,
        "window_count": len(windows),
        "fired_count": sum(1 for w in windows if w["fired"]),
        "windows": windows,
        "samples": samples,
    }
