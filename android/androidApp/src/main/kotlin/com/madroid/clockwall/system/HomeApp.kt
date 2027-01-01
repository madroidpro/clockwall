package com.madroid.clockwall.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * Home screen mode. The HOME entry is an activity-alias that is off until the user picks this mode,
 * so installing ClockWall never brings up a surprise "choose a home app" prompt.
 */
object HomeApp {
    fun component(context: Context) = ComponentName(context.packageName, "com.madroid.clockwall.HomeAlias")

    fun setEnabled(context: Context, on: Boolean) {
        val state = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        val pm = context.packageManager
        if (pm.getComponentEnabledSetting(component(context)) != state) {
            pm.setComponentEnabledSetting(component(context), state, PackageManager.DONT_KILL_APP)
        }
    }

    fun isEnabled(context: Context) =
        context.packageManager.getComponentEnabledSetting(component(context)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    /** Whether Home opens ClockWall right now. */
    fun isDefault(context: Context): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val r = context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
        return r?.activityInfo?.packageName == context.packageName
    }

    /** Android's "Default home app" screen, or its main settings where that screen doesn't exist. */
    fun openChooser(context: Context) {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK
        try {
            context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(flags))
        } catch (_: android.content.ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(flags))
        }
    }

    /** Android's screen saver settings, where ClockWall can be picked. */
    fun openScreenSaverSettings(context: Context) {
        try {
            context.startActivity(Intent(Settings.ACTION_DREAM_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: android.content.ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
