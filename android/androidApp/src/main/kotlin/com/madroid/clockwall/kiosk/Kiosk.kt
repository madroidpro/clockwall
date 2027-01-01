package com.madroid.clockwall.kiosk

import android.app.Activity
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.app.admin.SystemUpdatePolicy
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import com.madroid.clockwall.ClockWallApp
import com.madroid.clockwall.system.HomeApp

/**
 * Kiosk mode, for when ClockWall is device owner. Everything it turns on, [release] turns off again,
 * so switching back to App mode leaves the tablet as it was.
 */
class Kiosk(private val context: Context) {
    private val dpm = context.getSystemService(DevicePolicyManager::class.java)
    private val admin = ComponentName(context, KioskAdminReceiver::class.java)
    private val pkg = context.packageName

    val isDeviceOwner: Boolean get() = dpm?.isDeviceOwnerApp(pkg) == true

    fun inLockTask(): Boolean =
        context.getSystemService(ActivityManager::class.java)?.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE

    /** Puts the policies in force and pins [activity]. Returns false if ClockWall isn't device owner. */
    fun lock(activity: Activity): Boolean {
        if (!isDeviceOwner) return false
        val dpm = dpm ?: return false
        dpm.setLockTaskPackages(admin, arrayOf(pkg))
        if (Build.VERSION.SDK_INT >= 28) {
            // Nothing but ClockWall: no home, recents, notifications or status bar. The power menu stays,
            // so the tablet can still be restarted.
            dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS)
        }
        dpm.setKeyguardDisabled(admin, true)
        dpm.setStatusBarDisabled(admin, true)
        HomeApp.setEnabled(context, true)
        otherLaunchers().forEach { dpm.clearPackagePersistentPreferredActivities(admin, it.packageName) }
        dpm.addPersistentPreferredActivity(admin, homeFilter(), HomeApp.component(context))
        val plugged = BatteryManager.BATTERY_PLUGGED_AC or BatteryManager.BATTERY_PLUGGED_USB or BatteryManager.BATTERY_PLUGGED_WIRELESS
        dpm.setGlobalSetting(admin, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, plugged.toString())
        // System updates install between 2 and 4 am, when nobody is looking at the wall.
        dpm.setSystemUpdatePolicy(admin, SystemUpdatePolicy.createWindowedInstallPolicy(120, 240))
        if (!inLockTask()) activity.startLockTask()
        return true
    }

    /**
     * For "Leave kiosk for 10 minutes": unpins and gives back the tablet's own launcher, status bar and lock screen.
     * ClockWall comes off the lock-task list meanwhile; otherwise Android, going home as lock task ends, would
     * pin ClockWall again. Its home entry stays on (turning it off would close ClockWall if Home opened it);
     * the tablet's launcher is made the preferred home instead.
     */
    fun unlock(activity: Activity?) {
        val dpm = dpm
        if (dpm != null && isDeviceOwner) {
            dpm.setLockTaskPackages(admin, emptyArray())
            dpm.clearPackagePersistentPreferredActivities(admin, pkg)
            preferredLauncher()?.let { dpm.addPersistentPreferredActivity(admin, homeFilter(), it) }
            dpm.setStatusBarDisabled(admin, false)
            dpm.setKeyguardDisabled(admin, false)
        }
        if (inLockTask()) {
            try { activity?.stopLockTask() } catch (_: IllegalStateException) {} catch (_: SecurityException) {}
        }
    }

    /** Undoes everything [lock] did. The caller sets the home alias for the mode it switches to. */
    fun release(activity: Activity?) {
        unlock(activity)
        val dpm = dpm ?: return
        if (!isDeviceOwner) return
        otherLaunchers().forEach { dpm.clearPackagePersistentPreferredActivities(admin, it.packageName) }
        dpm.setGlobalSetting(admin, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, "0")
        dpm.setSystemUpdatePolicy(admin, null)
        cancelRelock()
    }

    /** After this, ClockWall can be uninstalled; kiosk needs the adb command again. */
    @Suppress("DEPRECATION") // clearDeviceOwnerApp is the only way for the owner itself to step down.
    fun removeDeviceOwner(activity: Activity?) {
        release(activity)
        if (isDeviceOwner) dpm?.clearDeviceOwnerApp(pkg)
    }

    /**
     * Brings ClockWall back and locks it at [at], even if the tablet is in another app. An in-app timer
     * does it on time while the app is running; the alarm, which Android may deliver some minutes late,
     * covers the app having been stopped meanwhile.
     */
    fun scheduleRelock(at: Long) {
        context.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, relockIntent())
        (context.applicationContext as? ClockWallApp)?.relockAt(at)
    }

    fun cancelRelock() {
        context.getSystemService(AlarmManager::class.java)?.cancel(relockIntent())
        (context.applicationContext as? ClockWallApp)?.relockAt(null)
    }

    private fun relockIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, RelockReceiver::class.java).setAction(RelockReceiver.ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** The tablet's other home apps, system ones first. */
    private fun otherLaunchers(): List<ComponentName> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo }
            .filter { it.packageName != pkg && it.packageName != "android" && it.packageName != "com.android.settings" }
            .sortedByDescending { it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
            .map { ComponentName(it.packageName, it.name) }
    }

    private fun preferredLauncher(): ComponentName? = otherLaunchers().firstOrNull()

    private fun homeFilter() = IntentFilter(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_HOME)
        addCategory(Intent.CATEGORY_DEFAULT)
    }

    companion object {
        const val PAUSE_MS = 10 * 60_000L
        const val ADB_COMMAND = "adb shell dpm set-device-owner com.madroid.clockwall/.kiosk.KioskAdminReceiver"
    }
}
