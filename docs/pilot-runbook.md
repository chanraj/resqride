# ResQRide Pilot Runbook

A practical guide for running the informal data-collection pilot with colleagues who
ride. This is **not** a safety-device deployment — see the disclaimer at the bottom.

## 0. What this pilot is (and isn't)
- **Goal:** collect real ride sensor data (acceleration, tilt, speed) across real
  phones and carry styles, and check that the background service survives on budget
  Android phones.
- **Not a goal:** trusting the crash alert. Detection is unvalidated, especially for
  phones carried in a pocket. Nobody should rely on it in an emergency.

---

## 1. Build & install the app

### Option A — Build in the cloud (no Android Studio, no SDK, no disk) ✅ recommended
The repo includes a GitHub Actions workflow ([.github/workflows/build-apk.yml])
that builds the APK on GitHub's servers. You only need to push the code.

1. Create a free repo on github.com (web UI, nothing to install).
2. Push this project to it:
   ```bash
   git remote add origin https://github.com/<you>/resqride.git
   git add -A && git commit -m "ResQRide pilot"
   git push -u origin main
   ```
3. On GitHub, open the **Actions** tab → the **Build pilot APK** run → wait for green.
4. Download the **resqride-pilot-debug-apk** artifact (a zip). Unzip → you have
   `pilot-app-debug.apk`.
5. Send that APK to the phone (WhatsApp/Drive/USB). On the phone, enable **Install
   unknown apps** for the app you used, tap the APK, install.

If the first run fails, the Actions log shows exactly why — share it and it's a quick fix.

### Option B — Android Studio (if you ever have space)
Open the repo root, let Gradle sync (JDK 17 / AGP 8.5 / Gradle 8.7), select the
**`pilot-app`** config, plug in a phone with USB debugging, click **Run**.

---

## 2. What the rider does (every shift)

1. Open **ResQRide Pilot**.
2. Type their **Rider ID** (anything consistent, e.g. `anil-01`).
3. Pick **how the phone is carried**: `mounted` (on a bike mount), `pocket`, or `bag`.
   - **This matters most.** Be honest each time — it changes how the data is read.
4. Tap **Start monitoring**. A persistent notification appears; leave it.
5. Grant **Location** and **Notification** permissions when asked.
6. **One-time per phone:** turn off battery optimization for the app (see §4), or the
   phone may kill it mid-ride.
7. Ride as normal for the shift.
8. At the end: tap **Stop monitoring**, then **Share logs**.

If the phone's carry style changes mid-day (mount → pocket), Stop, change the carry
selection, and Start again so each session is tagged correctly.

---

## 3. How riders share logs (no server needed)

Tap **Share logs (WhatsApp / email / Drive)**. The app zips the recorded CSVs and opens
the normal Android share sheet. The rider picks WhatsApp / Gmail / Drive and sends the
zip to you. That's it — no Wi-Fi setup, no IP addresses.

(There's also an **Upload to server** button for when your backend is reachable on the
same network — set `BASE_URL` in `MainActivity.kt` to your machine's LAN IP first. The
share-sheet route is simpler and recommended for an informal pilot.)

---

## 4. Per-OEM battery settings (do this or data goes missing)

Budget OEMs kill background apps aggressively. On the rider's phone:
- **Xiaomi/Redmi (MIUI):** Settings → Apps → ResQRide Pilot → Battery saver →
  **No restrictions**; also enable **Autostart**.
- **Oppo/Realme (ColorOS):** Settings → Battery → App battery management → allow
  background activity for the app.
- **Vivo (FuntouchOS):** Settings → Battery → Background power consumption → allow.
- **Stock/Samsung:** Settings → Apps → app → Battery → **Unrestricted**.

If you skip this, the service can be silently killed and you'll get partial logs.

---

## 5. How you use the collected data

1. **Collect:** save the zips colleagues send you, unzip them into one folder.
   Filenames look like `ride-anil_01-pocket-1719300000-0.csv` — they already carry the
   rider id, carry mode, and session.
2. **Import into the backend:**
   ```bash
   cd backend
   ./run.sh                 # backend on :8010, in another terminal
   python import_logs.py /path/to/unzipped/logs
   ```
   Each file is stored and tagged by carry mode automatically.
3. **Inspect & tune:** open http://localhost:8010 → **panel 4 (Pilot ride logs)**. Each
   log shows its carry mode. Click **Replay** to see where the current thresholds would
   fire, then adjust the sliders in panel 1 and replay again.
4. **Keep pocket and mounted separate.** Tune `mounted` logs against the tilt-based
   rules; treat `pocket`/`bag` as a different problem (the phone reports the leg, not
   the bike). The carry tag is what lets you split them.
5. **Label real incidents:** if a colleague actually had a spill (hopefully none),
   note the rider + rough time. Cross-referencing those against the logs is how you get
   true crash examples for Phase-2 — this is the cold-start dataset the whole pilot
   exists to produce.

---

## 6. Consent & privacy (not optional)
This app logs **continuous location and motion**. Before anyone installs it:
- Tell them exactly what's collected (GPS track + sensor data), where it goes (to you),
  and how long you'll keep it.
- Make it **voluntary**; let them stop and delete anytime (Stop monitoring; uninstall
  clears on-device logs).
- Don't share their location data with anyone else.

## Disclaimer
This is a research/data-collection build. It is **not** a certified or reliable safety
device and must not be presented or used as one.
