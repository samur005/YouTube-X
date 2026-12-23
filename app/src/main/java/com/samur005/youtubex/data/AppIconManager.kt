package com.samur005.youtubex.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppIconManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun applyIcon(style: AppIconStyle) {
        val pm = context.packageManager
        val darkComponent = ComponentName(context.packageName, "${context.packageName}.MainActivityDark")
        val lightComponent = ComponentName(context.packageName, "${context.packageName}.MainActivityLight")

        val (enableComp, disableComp) = when (style) {
            AppIconStyle.DARK_17 -> darkComponent to lightComponent
            AppIconStyle.LIGHT_16 -> lightComponent to darkComponent
        }

        pm.setComponentEnabledSetting(
            enableComp,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
        pm.setComponentEnabledSetting(
            disableComp,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
    }
}
