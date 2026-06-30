package com.resqride.sdk.alert

import android.os.Handler
import android.os.Looper

/**
 * Shows a 10-15s, one-tap-dismiss alert before any network call fires.
 *
 * Safety/liability requirement (see docs/build-context.md section 6.2) — exists
 * specifically to suppress false positives (kickstand drops, hard braking,
 * potholes) before they page ops or the rider's emergency contact. Must not be
 * skipped or shortened without explicit sign-off.
 *
 * This class owns the countdown timing only; the host app supplies the actual
 * UI (banner/overlay) and calls [cancel] when the rider taps dismiss.
 */
class CancellableAlert(
    private val countdownSeconds: Int = 15,
    private val handler: Handler = Handler(Looper.getMainLooper()),
) {
    private var cancelled = false
    private var pendingRunnable: Runnable? = null

    /**
     * Starts the countdown. [onTick] fires once per second with seconds remaining
     * (for rendering the UI), [onConfirmed] fires once if the countdown elapses
     * without cancellation, and [onCancelled] fires if [cancel] is called first.
     */
    fun show(
        onTick: (secondsRemaining: Int) -> Unit = {},
        onConfirmed: () -> Unit,
        onCancelled: () -> Unit,
    ) {
        cancelled = false
        tick(countdownSeconds, onTick, onConfirmed, onCancelled)
    }

    /** Called by the host UI when the rider taps the one-tap dismiss action. */
    fun cancel() {
        cancelled = true
        pendingRunnable?.let { handler.removeCallbacks(it) }
        pendingRunnable = null
    }

    private fun tick(
        secondsRemaining: Int,
        onTick: (Int) -> Unit,
        onConfirmed: () -> Unit,
        onCancelled: () -> Unit,
    ) {
        if (cancelled) {
            onCancelled()
            return
        }
        onTick(secondsRemaining)
        if (secondsRemaining <= 0) {
            onConfirmed()
            return
        }
        val runnable = Runnable { tick(secondsRemaining - 1, onTick, onConfirmed, onCancelled) }
        pendingRunnable = runnable
        handler.postDelayed(runnable, 1000L)
    }
}
