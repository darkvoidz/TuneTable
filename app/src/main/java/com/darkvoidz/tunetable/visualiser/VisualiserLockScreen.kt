package com.darkvoidz.tunetable.visualiser

import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.data.settings.AppSettings
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.playback.PlaybackService
import com.darkvoidz.tunetable.ui.theme.TuneTableTheme
import kotlinx.coroutines.delay

/**
 * Brings the visualiser up over the lock screen: when a locked phone wakes
 * while TuneTable plays and the setting is on.
 *
 * An app can't simply open a page from the background, so this asks the way
 * calls and alarms do: a notification carrying a full-screen intent, which
 * Android opens straight away while the lock screen shows. The notification
 * goes as soon as the page is up. Registered by [PlaybackService] for as long
 * as it runs.
 */
class VisualiserLockTrigger(
    private val context: Context,
    private val isPlaying: () -> Boolean,
) {
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> {
                    noteDirectResult()
                    if (LockPage.visible) return
                    if (!maybeDock()) maybeShow()
                }
                Intent.ACTION_SCREEN_OFF -> {
                    cancel(context)
                    startOnScreenOff()
                }
                Intent.ACTION_USER_PRESENT -> {
                    // Closed by hand, it stays away until the phone is next unlocked.
                    DockState.dismissed = false
                    cancel(context)
                }
            }
        }
    }
    private var registered = false

    fun register() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            registered = true
        }
    }

    fun unregister() {
        if (!registered) return
        runCatching { context.unregisterReceiver(receiver) }
        registered = false
        cancel(context)
    }

    /**
     * Dock mode: when the phone is locked (or its screen turned off) while
     * music plays, its page comes up over the lock screen and keeps the
     * screen on. True if it was asked for.
     */
    private fun maybeDock(): Boolean {
        if (AppSettings.visualiserCharging.value == "off") return false
        if (DockState.open) return true
        if (DockState.dismissed || !isPlaying()) return false
        present(dock = true)
        return true
    }

    /**
     * BitChord's way: the moment the screen goes off while music plays, open
     * the page straight away ("Display over other apps"), so it's already drawn
     * when the screen comes on, with no frame of the system lock screen first.
     * Android 15 and later, and OnePlus, realme and OPPO phones, often refuse
     * that start from the background; there the screen-on way below (the
     * full-screen notification) still brings it up.
     */
    private fun startOnScreenOff() {
        if (!isPlaying() || LockPage.visible) return
        val dock = AppSettings.visualiserCharging.value != "off" && !DockState.dismissed
        if (!dock && !AppSettings.visualiserLockScreen.value) return
        if (!android.provider.Settings.canDrawOverlays(context) || directBlocked(context)) return
        directAttemptAt = System.currentTimeMillis()
        runCatching { context.startActivity(openIntent(context, dock)) }
            .onFailure { directAttemptAt = 0L }
    }

    /**
     * Once the screen is back on: did the page opened at screen-off come up?
     * Two misses in a row and this phone isn't asked that way again; the
     * screen-on way carries on alone.
     */
    private fun noteDirectResult() {
        val asked = directAttemptAt
        if (asked == 0L) return
        directAttemptAt = 0L
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (LockPage.createdAt >= asked) {
            prefs.edit().putInt(KEY_DIRECT_MISSES, 0).apply()
        } else {
            val misses = prefs.getInt(KEY_DIRECT_MISSES, 0) + 1
            prefs.edit().putInt(KEY_DIRECT_MISSES, misses).apply()
        }
    }

    private var directAttemptAt = 0L

    private fun maybeShow() {
        if (!AppSettings.visualiserLockScreen.value) return
        if (!isPlaying()) return
        val keyguard = context.getSystemService(KeyguardManager::class.java) ?: return
        if (!keyguard.isKeyguardLocked) return
        present(dock = false)
    }

    private fun present(dock: Boolean) {
        val fsi = allowed(context)
        // Without the full-screen permission, try opening the page directly
        // ("Display over other apps"). Newer Android versions usually block that
        // from the background, so the full-screen notification is preferred.
        if (!fsi && android.provider.Settings.canDrawOverlays(context)) {
            val opened = runCatching { context.startActivity(openIntent(context, dock)) }.isSuccess
            if (opened) return
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID_V2,
                    context.getString(R.string.visualiser),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    setBypassDnd(false)
                },
            )
            val open = PendingIntent.getActivity(
                context,
                if (dock) 1 else 0,
                openIntent(context, dock),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            manager.deleteNotificationChannel(CHANNEL_ID)
            val notification = NotificationCompat.Builder(context, CHANNEL_ID_V2)
                .setSmallIcon(R.drawable.ic_notification_logo)
                .setContentTitle(context.getString(R.string.visualiser))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                // Android only opens a full-screen intent for a notification that is
                // allowed to alert: a "silent" one is filed away and never opens it.
                // The channel itself makes no sound and doesn't buzz.
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(false)
                .setAutoCancel(true)
                .setTimeoutAfter(10_000)
                .setFullScreenIntent(open, true)
                .build()
            manager.notify(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val EXTRA_DOCK = "dock"

        private const val PREFS = "visualiser_lock"
        private const val KEY_DIRECT_MISSES = "direct_start_misses"

        /**
         * Phones where opening the page at screen-off never works: OnePlus,
         * realme and OPPO (one family, one system), and any phone where it
         * has missed twice running.
         */
        fun directBlocked(context: Context): Boolean {
            val maker = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()
            if (listOf("oneplus", "realme", "oppo").any { it in maker }) return true
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_DIRECT_MISSES, 0) >= 2
        }

        fun openIntent(context: Context, dock: Boolean): Intent =
            Intent(context, VisualiserLockActivity::class.java)
                .putExtra(EXTRA_DOCK, dock)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

        /** Opens dock mode from the app itself, which may open pages while it's on screen. */
        fun openDock(context: Context) {
            if (DockState.open || DockState.dismissed) return
            runCatching { context.startActivity(openIntent(context, dock = true)) }
        }

        /** The first channel; gone, since a channel's settings can't be changed once made. */
        private const val CHANNEL_ID = "visualiser_lock_screen"
        private const val CHANNEL_ID_V2 = "visualiser_lock_screen_v2"
        private const val NOTIFICATION_ID = 0x5157

        fun cancel(context: Context) {
            runCatching { context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID) }
        }

        /** Whether TuneTable may open the page itself ("Display over other apps"). */
        fun canOpenItself(context: Context): Boolean = android.provider.Settings.canDrawOverlays(context)

        /** Opens Android's page for allowing full-screen notifications (Android 14 on). */
        fun askFullScreen(context: Context) {
            if (Build.VERSION.SDK_INT < 34) return
            runCatching {
                context.startActivity(
                    Intent(
                        android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        android.net.Uri.parse("package:" + context.packageName),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }

        /** Whether Android lets TuneTable open the visualiser over the lock screen by notification. */
        fun allowed(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= 34) {
                context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() ?: false
            } else {
                true
            }
    }
}

/**
 * The visualiser over the lock screen, with the clock, the song and its
 * controls. Nothing else of the app is reachable from here: back or tapping
 * away closes it to the lock screen, and unlocking closes it too.
 */
class VisualiserLockActivity : ComponentActivity() {
    /** Dock mode: stays awake, stays up after unlocking, goes when unplugged. */
    private var dock = false
    /** Closed by the dock itself (unplugged, music stopped), not by hand. */
    private var closedByDock = false

    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> { closedByDock = true; finish() }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LockPage.createdAt = System.currentTimeMillis()
        dock = intent?.getBooleanExtra(VisualiserLockTrigger.EXTRA_DOCK, false) == true
        VisualiserLockTrigger.cancel(this)
        if (dock) {
            DockState.open = true
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            // Not woken here: opened as the screen goes off, it waits for the screen to come on.
        }
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        enableEdgeToEdge()
        ContextCompat.registerReceiver(
            this,
            unlocked,
            IntentFilter(Intent.ACTION_USER_PRESENT),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        setContent {
            TuneTableTheme(darkTheme = true) {
                LockContent(
                    dock = dock,
                    onClose = ::finish,
                    onStopped = { closedByDock = true; finish() },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        LockPage.visible = true
    }

    override fun onStop() {
        LockPage.visible = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // Dock mode can open before the phone has locked; only unlocking closes it.
        if (dock) return
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard != null && !keyguard.isKeyguardLocked) { closedByDock = true; finish() }
    }

    override fun onDestroy() {
        LockPage.visible = false
        runCatching { unregisterReceiver(unlocked) }
        if (dock) {
            DockState.open = false
            // Closed by hand: not again until the phone is next plugged in.
            if (!closedByDock) DockState.dismissed = true
        }
        super.onDestroy()
    }
}

@Composable
private fun LockContent(dock: Boolean, onClose: () -> Unit, onStopped: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var song by remember { mutableStateOf<Song?>(null) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    DisposableEffect(Unit) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                playing = player.isPlaying
                duration = player.duration.coerceAtLeast(0L)
                song = player.currentMediaItem?.let { item ->
                    val m: MediaMetadata = item.mediaMetadata
                    Song(
                        videoId = item.mediaId,
                        title = m.title?.toString().orEmpty(),
                        artist = m.artist?.toString().orEmpty(),
                        thumbnailUrl = m.artworkUri?.toString(),
                    )
                }
            }
        }
        future.addListener(
            {
                val c = runCatching { future.get() }.getOrNull() ?: return@addListener
                controller = c
                c.addListener(listener)
                listener.onEvents(c, Player.Events(androidx.media3.common.FlagSet.Builder().build()))
            },
            ContextCompat.getMainExecutor(context),
        )
        onDispose {
            controller?.removeListener(listener)
            MediaController.releaseFuture(future)
            controller = null
        }
    }
    LaunchedEffect(controller) {
        while (true) {
            position = controller?.currentPosition ?: 0L
            delay(500)
        }
    }
    // Dock mode goes a minute after the music stops, back to the phone's own sleep.
    if (dock) {
        LaunchedEffect(playing, controller) {
            if (controller != null && !playing) {
                delay(60_000)
                onStopped()
            }
        }
    }
    val shows by AppSettings.dockShows.collectAsStateWithLifecycle()
    if (dock && shows != "visualiser") {
        DockScreen(
            song = song,
            playing = playing,
            positionMs = { controller?.currentPosition ?: 0L },
            durationMs = { duration },
            onPlayPause = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
            onNext = { controller?.seekToNextMediaItem() },
            onPrevious = { controller?.seekToPrevious() },
            clockOnly = shows == "clock",
        )
        androidx.activity.compose.BackHandler(onBack = onClose)
        return
    }
    VisualiserScreen(
        song = song,
        playing = playing,
        progress = { if (duration > 0L) position.toFloat() / duration else 0f },
        positionMs = { controller?.currentPosition ?: -1L },
        durationMs = { duration },
        onSeek = { f -> controller?.let { c -> if (duration > 0L) c.seekTo((duration * f).toLong()) } },
        onUnlock = {
            val activity = context as? android.app.Activity
            val keyguard = context.getSystemService(KeyguardManager::class.java)
            if (activity != null && keyguard != null && Build.VERSION.SDK_INT >= 26) keyguard.requestDismissKeyguard(activity, null) else onClose()
        },
        onPlayPause = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
        onNext = { controller?.seekToNextMediaItem() },
        onPrevious = { controller?.seekToPrevious() },
        onClose = onClose,
        lockScreen = true,
    )
}

/** Whether the lock screen page is up, and when it last opened. */
internal object LockPage {
    @Volatile var visible = false
    @Volatile var createdAt = 0L
}
