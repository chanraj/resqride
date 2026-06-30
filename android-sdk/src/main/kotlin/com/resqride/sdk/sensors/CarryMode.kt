package com.resqride.sdk.sensors

/**
 * How the rider carries the phone during a shift.
 *
 * This is the single most important label for the pilot dataset: a pocket-carried
 * phone reports the rider's leg, not the bike, so the Phase-1 tilt rule does not
 * apply to it. Mounted and pocket data must be tuned / trained separately, which is
 * only possible if every session is tagged with how the phone was carried.
 */
enum class CarryMode(val wireValue: String) {
    MOUNTED("mounted"),
    POCKET("pocket"),
    BAG("bag"),
    UNKNOWN("unknown");

    companion object {
        fun fromWire(value: String?): CarryMode =
            values().firstOrNull { it.wireValue == value?.lowercase() } ?: UNKNOWN
    }
}
