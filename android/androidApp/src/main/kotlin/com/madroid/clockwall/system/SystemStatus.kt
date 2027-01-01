package com.madroid.clockwall.system

/** What Android says about ClockWall's place on the tablet, re-read whenever the app comes back to the front. */
data class SystemStatus(
    /** Set with the one-time adb command; kiosk mode needs it. */
    val isDeviceOwner: Boolean = false,
    /** Home opens ClockWall. */
    val isDefaultHome: Boolean = false,
    /** The kiosk PIN's length, or null if none is set. */
    val pinLength: Int? = null,
    /** "Leave kiosk for 10 minutes" is running until then, else 0. */
    val kioskPausedUntil: Long = 0,
)
