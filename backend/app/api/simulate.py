from typing import List

from fastapi import APIRouter
from pydantic import BaseModel

from app.detection import SensorWindow, Thresholds, evaluate_window

router = APIRouter()


class ThresholdsIn(BaseModel):
    accel_spike: float = 25.0
    tilt_change: float = 45.0
    stillness_speed: float = 1.0
    stillness_samples: int = 5


class SimulateRequest(BaseModel):
    acceleration_magnitude: List[float]
    tilt_angle: List[float]
    speed: List[float]
    thresholds: ThresholdsIn = ThresholdsIn()


@router.post("/simulate")
def simulate(req: SimulateRequest):
    window = SensorWindow(
        acceleration_magnitude=req.acceleration_magnitude,
        tilt_angle=req.tilt_angle,
        speed=req.speed,
    )
    thresholds = Thresholds(
        accel_spike=req.thresholds.accel_spike,
        tilt_change=req.thresholds.tilt_change,
        stillness_speed=req.thresholds.stillness_speed,
        stillness_samples=req.thresholds.stillness_samples,
    )
    return evaluate_window(window, thresholds)
