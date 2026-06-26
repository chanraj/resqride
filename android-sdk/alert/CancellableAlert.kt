package com.resqride.sdk.alert

// Shows a 10-15s, one-tap-dismiss alert before any network call fires.
// Safety/liability requirement — must not be skipped or shortened without explicit sign-off.
class CancellableAlert(private val countdownSeconds: Int = 15) {
    fun show(onConfirmed: () -> Unit, onCancelled: () -> Unit) {
        TODO("render countdown UI; call onCancelled if dismissed, onConfirmed on timeout")
    }
}
