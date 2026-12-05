package com.darkvoidz.tunetable

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The home-screen icon choices. Each is an `<activity-alias>` in the manifest
 * carrying the launcher intent filter; exactly one is enabled at a time.
 * Every one is TuneTable's two slanted Ts on a record: Default is the dark
 * vinyl; the rest dress the record differently.
 */
enum class AppIcon(val alias: String, val iconRes: Int, val labelRes: Int) {
    Default("LauncherDefault", R.mipmap.ic_launcher, R.string.app_icon_default),
    Record("LauncherRecord", R.mipmap.ic_icon_record, R.string.app_icon_record),
    Grooves("LauncherGrooves", R.mipmap.ic_icon_grooves, R.string.app_icon_grooves),
    Solid("LauncherSolid", R.mipmap.ic_icon_solid, R.string.app_icon_solid),
    Label("LauncherLabel", R.mipmap.ic_icon_label, R.string.app_icon_label),
    // Keeps Pastel's alias, which it replaced, so a launcher showing Pastel keeps an icon.
    Cutout("LauncherPastel", R.mipmap.ic_icon_cutout, R.string.app_icon_cutout),
    Ink("LauncherInk", R.mipmap.ic_icon_ink, R.string.app_icon_ink);

    private fun component(context: Context) =
        ComponentName(context.packageName, "com.darkvoidz.tunetable.$alias")

    companion object {
        fun current(context: Context): AppIcon {
            val pm = context.packageManager
            return entries.firstOrNull {
                pm.getComponentEnabledSetting(it.component(context)) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } ?: Default
        }

        /** Enables [icon] before disabling the rest so there is never a moment with no launcher entry. */
        fun apply(context: Context, icon: AppIcon) {
            val pm = context.packageManager
            pm.setComponentEnabledSetting(
                icon.component(context),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            entries.filter { it != icon }.forEach {
                pm.setComponentEnabledSetting(
                    it.component(context),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
