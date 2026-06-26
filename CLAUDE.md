# ResQRide — Crash-Detection SDK

This is a separate project from Arcus/app_service. Do not mix context between them —
this repo only concerns the rider crash-detection SDK and its backend.

## What this is
A lightweight Android SDK embedded into a delivery rider app (B2B2C) that detects
likely falls/crashes from phone sensors alone and alerts ops + emergency contact with
GPS, faster than today's 20-40+ min "missed check-in" detection loop.

See `docs/build-context.md` for the full product/architecture/decisions doc — read it
before making any architectural change. Key decisions already made (do not relitigate
without good reason):
- Android only, Kotlin, no cross-platform layer, no iOS for the pilot.
- Backend: Python + FastAPI.
- On-device ML: TensorFlow Lite, only once a trained model exists.
- Detection: Phase 1 = rule-based thresholds only, zero ML. Phase 2 (post-pilot data)
  = LightGBM on windowed features, not deep learning.
- Out of scope for MVP: video/camera, direct police/emergency dispatch integration,
  traffic-violation detection, "crime" detection.
- Foreground service with persistent notification is mandatory (OEM background-kill risk
  on Xiaomi/Oppo/Vivo).
- Cancellable in-app alert (10-15s, one-tap dismiss) before any network call — this is a
  safety/liability requirement, not a UX nicety.
- Network client must queue/retry locally — connectivity on delivery routes is unreliable.

## Structure
```
android-sdk/      Kotlin SDK (sensors/, detection/, alert/, network/)
backend/           Python + FastAPI (app/api, app/services, app/models)
docs/              build-context.md (full spec) + ongoing design notes
```
