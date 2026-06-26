# Crash-Detection SDK — Build Context

## 1. What this project is
A lightweight SDK that gets embedded into an existing two-wheeler delivery rider app
(e.g. a quick-commerce or last-mile logistics platform's own Android app). It detects
when a rider has likely fallen or crashed, using only the phone's built-in sensors,
and alerts the platform's operations team and the rider's emergency contact with GPS
location, fast enough to beat the current "rider missed a delivery check-in" detection
loop, which today often takes 20-40+ minutes.

**Target users:** two-wheeler (motorcycle/scooter) delivery riders in India, using
mid-range/budget Android phones, already running the platform's delivery app for
navigation.

**Distribution model:** B2B2C. This is not a consumer app. It ships as a library
integrated into a delivery/logistics platform's existing rider app. The platform is
the customer; the rider is the end user who never installs anything separately.

**Why no new hardware:** riders already run the delivery app with GPS active for
navigation. Requiring a separate dashcam or device would kill adoption. The entire
MVP must work from phone sensors alone.

## 2. Scope — what this SDK does and does NOT do
**In scope for MVP:**
- Detect a likely fall/crash event using on-device sensor data only
- Show the rider a cancellable in-app alert before anything is sent out
- If not cancelled, send a GPS-tagged event to a cloud backend
- Backend notifies the platform's ops dashboard and the rider's saved emergency
  contact (SMS)

**Explicitly out of scope for MVP** (do not build, do not scaffold for, even as stubs):
- Video capture or any dashcam/camera-based detection
- Direct integration with police/emergency dispatch (112, etc.) — any real dispatch
  integration requires certification and a government/B2G relationship, not a
  software feature
- Traffic violation detection
- "Crime" detection of any kind
- iOS support — Android only for now; do not build a cross-platform abstraction layer
  prematurely

## 3. Architecture
The SDK is a **library**, not a standalone app. It is integrated into a host app (the
platform's existing rider app) and talks out to a separate cloud backend.

```
Phone sensors (OS-level, accessed via permissions)
        |
        v
Delivery rider app (host — not ours, we integrate into it)
  └── Crash-detection SDK (what we build)
        |
        v
Cloud alert backend (separate service, ours)
  -> notifies ops dashboard + rider's emergency contact
```

### SDK internal components (four things to build)
| Component | Responsibility |
|---|---|
| **Sensors module** | Reads accelerometer, gyroscope, GPS, and derived speed continuously while the rider app is active/on-duty |
| **ML/detection module** | Runs the crash-detection logic on-device (see Section 5 — phased approach) |
| **Alert UI module** | Shows the cancellable in-app alert (10-15s countdown, one-tap dismiss) when an event is detected |
| **Network client** | Sends the confirmed event (GPS, timestamp, rider ID, raw sensor snippet) to the cloud backend; must queue/retry on poor connectivity |

## 4. Language & stack decisions (already made — do not relitigate without good reason)
- **Android only, Kotlin.** Google's recommended language for Android; coroutines make
  continuous sensor-stream handling much cleaner than callback-based Java. Target
  mid-range/budget Android devices (Android 9+ recommended baseline — confirm actual
  OS-version distribution among target riders before finalizing minSdk).
- **No iOS.** Do not build a cross-platform abstraction (no KMP/Flutter/React Native
  layer) for the pilot. Indian delivery riders are overwhelmingly Android. Revisit only
  if a future partner explicitly requires iOS.
- **On-device ML runtime: TensorFlow Lite**, if/when a trained model is introduced (see
  Section 5). Most mature Android-native toolchain, good docs, supports quantization.
  Only switch to ONNX Runtime if iOS support is added later and one shared model format
  becomes worth the tradeoff.
- **Backend: Python + FastAPI.** Handles alert ingestion, ops notification fan-out
  (SMS/dashboard), and will later host the model-training pipeline once pilot data
  exists.

## 5. Detection approach — build in phases, do not over-engineer the model upfront
**Phase 1 (MVP, what should be built first):** Pure rule-based thresholds. No trained
model at all.
- Large spike in acceleration magnitude (sudden deceleration/impact)
- Combined with a large, abrupt change in device tilt/orientation (bike going down)
- Followed by a period of near-stillness (a fallen rider/bike doesn't keep moving the
  way an upright, ridden bike does)
- Tune thresholds against real Indian road conditions: potholes, speed breakers, and
  riders intentionally stopping and dropping the kickstand are the main false-positive
  sources to test against, not theoretical edge cases.

**Phase 2 (after pilot data exists):** Train a lightweight classifier —
gradient-boosted trees (LightGBM), not a neural network — on windowed features (jerk,
tilt angle, stillness duration, speed-drop rate) extracted from real pilot sensor logs
labeled against the platform's own incident reports. Export via TensorFlow Lite for
on-device inference. Do not attempt deep learning (CNN/LSTM) unless Phase 2 tree models
prove clearly insufficient — they won't, for this signal.

**Cold-start data plan:** there is no labeled crash dataset at project start. The pilot
itself generates it: log raw sensor windows continuously (or in a rolling buffer)
during rider shifts, and cross-reference against the partner platform's existing
incident/accident logs to get real labels. Do not block Phase 1 launch on having a
trained model — Phase 1 ships with zero training data by design.

## 6. Critical caveats — read before building, these will silently break things if ignored
1. **Android background-service killing (the single biggest real-world risk).**
   Budget-phone OEMs common among Indian riders — Xiaomi (MIUI), Oppo, Vivo — are
   significantly more aggressive than stock Android at killing background services to
   save battery. If the sensor-monitoring service gets silently killed mid-shift,
   detection just stops working with no error, no crash, no log. Mitigation: run as a
   **foreground service with a persistent (but unobtrusive) notification**. Budget real
   test time specifically on these OEMs' devices, not just Pixel/Samsung — this is
   where it will actually break, and it won't show up in a developer's own-phone
   testing.
2. **Cancel window is a safety/liability feature, not a UX nicety.** 10-15 seconds,
   one-tap dismiss, shown before any network call fires. This exists specifically to
   suppress false-positive alerts (kickstand drops, hard braking, potholes) before they
   create false alarms for ops or the rider's emergency contact. Do not ship without it.
3. **Connectivity is unreliable on delivery routes.** The network client must queue
   events locally and retry, not assume an immediate successful POST. Riders move
   through low-signal areas constantly.
4. **Battery impact is a hard constraint, not an afterthought.** Continuous sensor
   polling at the wrong frequency will visibly drain battery on a budget phone over a
   10-12 hour shift — riders and platform ops will notice and complain immediately if
   this happens. Sensor sampling rate and any wake-lock usage need explicit tuning and
   battery-impact testing, not just "make it work."
5. **No video, no audio capture, ever, for this MVP.** Even if it would technically
   improve detection confidence, it's out of scope — raises privacy, storage, and
   bandwidth issues that aren't worth taking on before the core sensor-only approach is
   validated.
6. **Threshold tuning is the real engineering work, not the architecture.** The hardest
   part of this build is not the code structure above — it's calibrating Phase 1
   thresholds against real Indian road/riding conditions. Treat this as an explicit,
   ongoing tuning task with real ride-test data, not a one-time constant to set and
   forget.

## 7. Success metrics for the pilot (what "working" means)
- **False-positive rate per rider per week** — the metric that determines whether
  ops/riders tune the alert out. This matters more than raw detection sensitivity.
- **True-positive detection rate**, measured against the partner platform's existing
  incident logs.
- **Time-to-notification improvement** versus the platform's current process (today:
  rider doesn't show up → ops calls → eventual escalation, often 20-40+ minutes after
  the fact).

## 8. Open questions — not yet decided, flag rather than assume
- Minimum supported Android version (depends on target riders' actual device
  distribution — needs real data from a pilot partner, not an assumption)
- Exact sensor sampling rate / battery-impact tradeoff numbers
- Whether the emergency-contact SMS uses a third-party SMS gateway or the platform's
  own existing notification infra
- Commercial/pricing model post-pilot (per-rider/month vs. revenue share) — not a build
  concern yet, but will come up once a pilot partner is engaged
