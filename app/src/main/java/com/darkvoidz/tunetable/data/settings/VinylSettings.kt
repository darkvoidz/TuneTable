package com.darkvoidz.tunetable.data.settings

import android.content.Context
import android.content.SharedPreferences
import com.darkvoidz.tunetable.playback.VinylSound
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The ready-made sounds on the Vinyl sound page. */
enum class VinylPreset { OFF, LIGHT, CLASSIC, WORN, LOFI, SLOWED, CUSTOM }

/** Every amount the vinyl effect has, 0 to 1, and the speed (0.7 to 1.2). */
data class VinylAmounts(
    val crackle: Float = 0f,
    val warmth: Float = 0f,
    val wobble: Float = 0f,
    val muffle: Float = 0f,
    val echo: Float = 0f,
    val grit: Float = 0f,
    val speed: Float = 1f,
)

/**
 * Vinyl sound's settings: which preset, and the amounts it is set to. Kept in
 * its own preferences file and pushed straight to [VinylSound], which the
 * audio thread reads.
 */
/** How fast Lo-fi plays a song: slowed, and as much lower in pitch. */
const val LOFI_SPEED = 0.91f

/** The turntable speeds the quick sheet offers, against a record cut at 45: 16⅔, 33⅓, 45 and 78. */
val TURNTABLE_SPEEDS = listOf("16⅔" to 0.8f, "33⅓" to LOFI_SPEED, "45" to 1f, "78" to 1.15f)

object VinylSettings {
    val preset = MutableStateFlow(VinylPreset.OFF)
    val amounts = MutableStateFlow(VinylAmounts())

    /** The preset to go back to when Lo-fi is switched off from the player. */
    private var beforeLofi = VinylPreset.OFF

    /**
     * The listener's own Custom sound, kept apart from [amounts] so that going
     * to a preset or Lo-fi and back to Custom brings it back, instead of
     * calling whatever was last playing "Custom".
     */
    private var customAmounts = VinylAmounts()
    private lateinit var prefs: SharedPreferences
    private var appContext: Context? = null

    /**
     * Raised when Vinyl sound or Lo-fi is switched on with earphones or
     * headphones in, unless the listener has said not to show it again.
     * Read by [HeadphoneWarning].
     */
    val headphoneWarning = MutableStateFlow(false)

    val lofiOn: Boolean get() = preset.value == VinylPreset.LOFI

    fun presetAmounts(p: VinylPreset): VinylAmounts = when (p) {
        VinylPreset.OFF -> VinylAmounts()
        // A faint record: a little surface, a little warmth.
        VinylPreset.LIGHT -> VinylAmounts(crackle = 0.3f, warmth = 0.35f, wobble = 0.12f)
        // Clearly a record: its surface crackling under the song, warmer bass,
        // rounded highs, a gentle wow and a breath of room.
        VinylPreset.CLASSIC -> VinylAmounts(crackle = 0.55f, warmth = 0.6f, wobble = 0.25f, echo = 0.12f)
        // A well-played flea-market record: dusty, narrower, wobblier, duller.
        VinylPreset.WORN -> VinylAmounts(crackle = 0.85f, warmth = 0.8f, wobble = 0.45f, muffle = 0.28f, grit = 0.12f)
        // Lo-fi hip hop: thin and dull like a sample off a record, glued by a
        // tape compressor and a little crunch, wobbling, crackling, in a small
        // room — and a touch slower (33⅓).
        VinylPreset.LOFI -> VinylAmounts(crackle = 0.45f, warmth = 0.55f, wobble = 0.4f, muffle = 0.6f, echo = 0.3f, grit = 0.35f, speed = LOFI_SPEED)
        // Slowed + reverb: clean but slower and deeper (16⅔), in a big dreamy
        // room, with only a hint of the record.
        VinylPreset.SLOWED -> VinylAmounts(crackle = 0.06f, warmth = 0.25f, wobble = 0.05f, muffle = 0.12f, echo = 0.72f, speed = 0.8f)
        VinylPreset.CUSTOM -> customAmounts
    }

    fun init(context: Context) {
        prefs = context.getSharedPreferences("tunetable_vinyl", Context.MODE_PRIVATE)
        appContext = context.applicationContext
        preset.value = runCatching { VinylPreset.valueOf(prefs.getString("preset", null).orEmpty()) }
            .getOrDefault(VinylPreset.OFF)
        beforeLofi = runCatching { VinylPreset.valueOf(prefs.getString("before_lofi", null).orEmpty()) }
            .getOrDefault(VinylPreset.OFF)
        amounts.value = VinylAmounts(
            crackle = prefs.getFloat("crackle", 0f),
            warmth = prefs.getFloat("warmth", 0f),
            wobble = prefs.getFloat("wobble", 0f),
            muffle = prefs.getFloat("muffle", 0f),
            echo = prefs.getFloat("echo", 0f),
            grit = prefs.getFloat("grit", 0f),
            speed = prefs.getFloat("speed", 1f),
        )
        // Presets retuned since they were saved: a sound still exactly as an
        // earlier version's preset made it follows the preset to its new
        // settings. One the listener has adjusted is left alone.
        when (preset.value) {
            VinylPreset.LIGHT, VinylPreset.CLASSIC, VinylPreset.WORN, VinylPreset.SLOWED ->
                amounts.value = presetAmounts(preset.value)
            // Any of the earlier Lo-fi tunings, untouched, moves to the new one.
            VinylPreset.LOFI -> if (
                (amounts.value.echo == 0.65f && amounts.value.muffle == 0.45f) ||
                amounts.value == presetAmounts(VinylPreset.LOFI).copy(speed = 0.9f)
            ) {
                amounts.value = presetAmounts(VinylPreset.LOFI)
            }
            else -> Unit
        }
        customAmounts = if (prefs.contains("custom_crackle")) {
            VinylAmounts(
                crackle = prefs.getFloat("custom_crackle", 0f),
                warmth = prefs.getFloat("custom_warmth", 0f),
                wobble = prefs.getFloat("custom_wobble", 0f),
                muffle = prefs.getFloat("custom_muffle", 0f),
                echo = prefs.getFloat("custom_echo", 0f),
                grit = prefs.getFloat("custom_grit", 0f),
                speed = prefs.getFloat("custom_speed", 1f),
            )
        } else if (preset.value == VinylPreset.CUSTOM) {
            amounts.value
        } else {
            presetAmounts(VinylPreset.CLASSIC)
        }
        push()
    }

    /**
     * The on switch: back to the sound that was on when it was turned off —
     * the same preset, and the same knobs — rather than always Classic.
     */
    fun turnOn() {
        if (preset.value != VinylPreset.OFF) return
        val last = runCatching {
            VinylPreset.valueOf(if (::prefs.isInitialized) prefs.getString("last_on", null).orEmpty() else "")
        }.getOrDefault(VinylPreset.CLASSIC).takeIf { it != VinylPreset.OFF } ?: VinylPreset.CLASSIC
        choose(last)
        // An adjusted Lo-fi comes back adjusted.
        if (last == VinylPreset.LOFI && ::prefs.isInitialized && prefs.contains("last_on_crackle")) {
            amounts.value = VinylAmounts(
                crackle = prefs.getFloat("last_on_crackle", 0f),
                warmth = prefs.getFloat("last_on_warmth", 0f),
                wobble = prefs.getFloat("last_on_wobble", 0f),
                muffle = prefs.getFloat("last_on_muffle", 0f),
                echo = prefs.getFloat("last_on_echo", 0f),
                grit = prefs.getFloat("last_on_grit", 0f),
                speed = prefs.getFloat("last_on_speed", LOFI_SPEED),
            )
            save()
        }
    }

    /**
     * Whether "Made for vinyl"'s hint to try Vinyl Sound has been shown; it
     * is shown once, ever. Marks it shown as it answers.
     */
    fun takeVinylCrateHint(): Boolean {
        if (!::prefs.isInitialized || prefs.getBoolean("crate_hint_shown", false)) return false
        prefs.edit().putBoolean("crate_hint_shown", true).apply()
        return true
    }

    /** The off switch, remembering what was on for [turnOn]. */
    fun turnOff() {
        val was = preset.value
        if (was == VinylPreset.OFF) return
        if (::prefs.isInitialized) {
            val a = amounts.value
            prefs.edit()
                .putString("last_on", was.name)
                .putFloat("last_on_crackle", a.crackle).putFloat("last_on_warmth", a.warmth)
                .putFloat("last_on_wobble", a.wobble).putFloat("last_on_muffle", a.muffle)
                .putFloat("last_on_echo", a.echo).putFloat("last_on_grit", a.grit)
                .putFloat("last_on_speed", a.speed)
                .apply()
        }
        choose(VinylPreset.OFF)
    }

    fun choose(p: VinylPreset) {
        if (p != VinylPreset.OFF && preset.value == VinylPreset.OFF) maybeWarnAboutHeadphones()
        if (p != VinylPreset.LOFI) beforeLofi = p
        preset.value = p
        amounts.value = presetAmounts(p)
        save()
    }

    /** A slider moved: the sound is the listener's own from here. Lo-fi keeps its name. */
    fun adjust(change: (VinylAmounts) -> VinylAmounts) {
        if (preset.value == VinylPreset.OFF) maybeWarnAboutHeadphones()
        amounts.value = change(amounts.value)
        if (preset.value != VinylPreset.LOFI) preset.value = VinylPreset.CUSTOM
        if (preset.value == VinylPreset.CUSTOM) customAmounts = amounts.value
        save()
    }

    /** The listener ticked "Don't show this again". */
    fun stopHeadphoneWarnings() {
        if (::prefs.isInitialized) prefs.edit().putBoolean("skip_headphone_warning", true).apply()
        headphoneWarning.value = false
    }

    private fun maybeWarnAboutHeadphones() {
        // Nothing to warn about while the sound itself is off.
        if (!turntableOn) return
        if (::prefs.isInitialized && prefs.getBoolean("skip_headphone_warning", false)) return
        val context = appContext ?: return
        if (headphonesConnected(context)) headphoneWarning.value = true
    }

    /** Whether sound is going to something worn on or in the ears. */
    private fun headphonesConnected(context: Context): Boolean {
        val audio = context.getSystemService(android.media.AudioManager::class.java) ?: return false
        val worn = setOf(
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET,
            android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            android.media.AudioDeviceInfo.TYPE_USB_HEADSET,
        ) + if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            setOf(android.media.AudioDeviceInfo.TYPE_BLE_HEADSET)
        } else {
            emptySet()
        }
        return runCatching {
            audio.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).any { it.type in worn }
        }.getOrDefault(false)
    }

    /** The player's ☕: Lo-fi on, or back to whatever was set before it. */
    fun toggleLofi() {
        if (lofiOn) choose(beforeLofi) else {
            beforeLofi = preset.value
            choose(VinylPreset.LOFI)
        }
    }

    private fun save() {
        if (::prefs.isInitialized) {
            val a = amounts.value
            prefs.edit()
                .putString("preset", preset.value.name)
                .putString("before_lofi", beforeLofi.name)
                .putFloat("crackle", a.crackle).putFloat("warmth", a.warmth).putFloat("wobble", a.wobble)
                .putFloat("muffle", a.muffle).putFloat("echo", a.echo).putFloat("grit", a.grit)
                .putFloat("speed", a.speed)
                .putFloat("custom_crackle", customAmounts.crackle).putFloat("custom_warmth", customAmounts.warmth)
                .putFloat("custom_wobble", customAmounts.wobble).putFloat("custom_muffle", customAmounts.muffle)
                .putFloat("custom_echo", customAmounts.echo).putFloat("custom_grit", customAmounts.grit)
                .putFloat("custom_speed", customAmounts.speed)
                .apply()
        }
        push()
    }

    /** Turntable mode went on or off: Vinyl sound follows it. */
    fun refresh() = push()

    /** Vinyl sound is heard only in Turntable mode; off, the chosen preset is kept but silent. */
    private val turntableOn: Boolean get() = AppSettings.turntableOn.value

    private fun push() {
        val a = amounts.value
        val on = preset.value != VinylPreset.OFF && turntableOn
        VinylSound.crackle = a.crackle
        VinylSound.warmth = a.warmth
        VinylSound.wobble = a.wobble
        VinylSound.muffle = a.muffle
        VinylSound.echo = a.echo
        VinylSound.grit = a.grit
        VinylSound.enabled = on && (a.crackle + a.warmth + a.wobble + a.muffle + a.echo + a.grit) > 0f
        refreshSpeed()
    }

    /** The playback speed Lo-fi asks for; 1 whenever it is off. */
    val speed: StateFlow<Float> get() = speedFlow
    private val speedFlow = MutableStateFlow(1f)
    internal fun refreshSpeed() {
        speedFlow.value = if (preset.value != VinylPreset.OFF && turntableOn) amounts.value.speed.coerceIn(0.7f, 1.2f) else 1f
    }

    /** The speed the players should run at: the listener's own, slowed further by Lo-fi. */
    fun effectiveSpeed(): Float = AppSettings.playbackSpeed.value * speedFlow.value

    /** The pitch Lo-fi asks for: as low as it is slow, the "slowed" sound. */
    val pitch: Float get() = speedFlow.value
}
