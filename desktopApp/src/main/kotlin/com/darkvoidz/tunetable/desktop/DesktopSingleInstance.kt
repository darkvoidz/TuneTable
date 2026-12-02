package com.darkvoidz.tunetable.desktop

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * One TuneTable at a time. Opening it again — from the Start menu while it
 * sits in the tray, say — brings the running one forward instead of starting a
 * second player beside it: two copies meant two cards in Windows' media flyout,
 * one of them stale, whose pause paused nothing that was playing.
 *
 * The first copy listens on a port of its own on this computer only; a second
 * one finds it there, asks it to come forward, and quits. Something else
 * holding that port doesn't stop TuneTable starting: only a copy that answers
 * as TuneTable counts.
 */
internal object DesktopSingleInstance {
    private const val PORT = 47_702
    private const val HELLO = "tunetable-desktop"

    private val _raised = MutableStateFlow(0)

    /** Bumped each time another copy asked this one to come forward. */
    val raised: StateFlow<Int> = _raised

    /** True when this is the only copy and should carry on; false when it handed over and should quit. */
    fun claim(): Boolean {
        val server = runCatching {
            ServerSocket().apply { bind(InetSocketAddress(InetAddress.getLoopbackAddress(), PORT)) }
        }.getOrNull()
        if (server != null) {
            Thread({ listen(server) }, "tunetable-single-instance").apply { isDaemon = true }.start()
            return true
        }
        // Taken: by an earlier TuneTable, or by something else entirely.
        return !askRunningCopyToShow()
    }

    private fun listen(server: ServerSocket) {
        while (true) {
            val client = runCatching { server.accept() }.getOrNull() ?: return
            runCatching {
                client.use {
                    it.getOutputStream().write("$HELLO\n".toByteArray())
                    it.getOutputStream().flush()
                }
                DesktopWindowVisibility.show()
                _raised.value++
            }
        }
    }

    /** True when a running TuneTable answered and was asked forward. */
    private fun askRunningCopyToShow(): Boolean = runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), PORT), 1_000)
            socket.soTimeout = 1_000
            BufferedReader(InputStreamReader(socket.getInputStream())).readLine() == HELLO
        }
    }.getOrDefault(false)
}
