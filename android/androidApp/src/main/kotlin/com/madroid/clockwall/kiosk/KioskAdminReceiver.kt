package com.madroid.clockwall.kiosk

import android.app.admin.DeviceAdminReceiver

/**
 * Makes ClockWall eligible to be device owner, set once with
 * `adb shell dpm set-device-owner com.madroid.clockwall/.kiosk.KioskAdminReceiver`.
 * Only the system can talk to it (it's guarded by BIND_DEVICE_ADMIN).
 */
class KioskAdminReceiver : DeviceAdminReceiver()
