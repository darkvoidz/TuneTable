package com.darkvoidz.tunetable.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The system material behind the window. */
internal enum class DesktopBackdrop(
    /** What [DesktopWindowsFrame.setBackdrop] takes: DWM's DWMSBT_* value, or 0 for none. */
    val nativeKind: Int,
    val label: String,
) {
    OFF(0, "Off"),
    MICA(2, "Mica"),
    ACRYLIC(3, "Acrylic"),
}

/**
 * Windows 11's Mica and Acrylic, drawn by DWM behind the window.
 *
 * The window itself is created transparent whenever the material is possible at all — transparency
 * is fixed when the window is made — so switching between the three here is live, with no restart.
 * Compose decides whether the material also reaches the app background via [appBackground].
 */
internal object DesktopWindowBackdrop {

    internal const val KEY = "window_backdrop"

    /**
     * Whether this window can carry a material: Windows 11 and the native frame. Decided once, at
     * start, because it decides whether the window is created transparent.
     */
    val available: Boolean =
        DesktopPlatform.isWindows && DesktopPlatform.drawsOwnWindowFrame &&
            System.getProperty("os.name").orEmpty().contains("11")

    /**
     * Whether the window is created transparent, which only Mica and Acrylic need. A transparent
     * window costs every frame on Windows (each one is blended with the desktop behind it), and
     * the TuneTable look paints its own ground and never uses a material, so only a window opened
     * in the Windows 11 look is made transparent. Decided at start: switching to the Windows 11
     * look later brings its material in at the next start.
     */
    val windowTransparent: Boolean =
        available && DesktopPersistence().string("desktop_look", "TUNETABLE") == "WINDOWS11"

    private val _selected = MutableStateFlow(
        runCatching { DesktopBackdrop.valueOf(DesktopPersistence().string(KEY, DesktopBackdrop.MICA.name)) }
            .getOrDefault(DesktopBackdrop.MICA),
    )

    /** What Settings shows and writes. */
    val selected: StateFlow<DesktopBackdrop> = _selected

    /**
     * Whether the material reaches the page as well as the chrome: always, in the Windows 11 look,
     * whose material is the background; there is none at all in the TuneTable look.
     */
    val appBackground: StateFlow<Boolean> = MutableStateFlow(true)

    private val _active = MutableStateFlow(DesktopBackdrop.OFF)

    /**
     * The material actually behind the window right now. Off until the native frame is installed,
     * and off if Windows turned the request down (a Windows 11 build before 22H2 has no backdrop
     * attribute): the chrome only goes translucent over a material that is really there.
     */
    val active: StateFlow<DesktopBackdrop> = _active

    fun set(value: DesktopBackdrop) {
        DesktopPersistence().saveString(KEY, value.name)
        _selected.value = value
        apply()
    }


    /** Asks DWM for the selected material; called once the native frame is in place, and on every change. */
    fun apply() {
        if (!available) return
        // An opaque window can't show a material: the chrome stays solid until the next start.
        if (!windowTransparent) {
            _active.value = DesktopBackdrop.OFF
            return
        }
        // Only the Windows 11 look has a material; the TuneTable look paints its own ground.
        val wanted = when {
            !DesktopLook.windows11 -> DesktopBackdrop.OFF
            _selected.value == DesktopBackdrop.OFF -> DesktopBackdrop.MICA
            else -> _selected.value
        }
        val applied = DesktopWindowsFrame.setBackdrop(wanted.nativeKind)
        _active.value = if (applied) wanted else DesktopBackdrop.OFF
        if (!applied && wanted != DesktopBackdrop.OFF) {
            DesktopTrackLog.log("window backdrop: Windows declined ${wanted.label}")
        }
    }

}
