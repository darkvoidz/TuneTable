package com.darkvoidz.tunetable.desktop

import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import java.net.URI
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.cancellation.CancellationException

/**
 * Interactive Windows sign-in for Chromium browsers.
 *
 * Current Chrome protects account cookies with App-Bound Encryption, deliberately preventing a
 * different executable from decrypting the main profile. Google also rejects account login while
 * remote debugging is active. We therefore sign in normally in a separate browser profile first;
 * after that window closes, the same profile is opened headlessly with loopback debugging only
 * long enough for Chrome to hand the completed session back to TuneTable.
 */
internal object DesktopBrowserSignIn {
    data class Browser(val name: String, val executable: Path, val isDefault: Boolean = false) {
        val label: String get() = "Sign in with $name"
    }

    private val json = Json { ignoreUnknownKeys = true }

    /** The window being signed in to, so [finish] can close it. */
    @Volatile
    private var signingIn: Process? = null

    /** The profile folder being signed in to. */
    @Volatile
    private var signingInProfile: Path? = null

    /** When [finish] was pressed, to stop waiting politely after a while; 0 when it wasn't. */
    @Volatile
    private var finishRequestedAt = 0L

    /**
     * Every Chromium browser installed for the interactive Windows path, one per browser,
     * Windows' default browser first.
     */
    fun installed(): List<Browser> {
        if (!DesktopPlatform.isWindows) return emptyList()
        val local = environmentPath("LOCALAPPDATA", "AppData/Local")
        val roots = listOfNotNull(
            local,
            System.getenv("ProgramFiles")?.let(Paths::get),
            System.getenv("ProgramFiles(x86)")?.let(Paths::get),
        )
        val known = listOf(
            "Chrome" to "Google/Chrome/Application/chrome.exe",
            "Brave" to "BraveSoftware/Brave-Browser/Application/brave.exe",
            "Edge" to "Microsoft/Edge/Application/msedge.exe",
            "Vivaldi" to "Vivaldi/Application/vivaldi.exe",
        )
        val default = defaultBrowserName()
        return known.mapNotNull { (name, relative) ->
            roots.firstNotNullOfOrNull { root -> candidate(name, root.resolve(relative)) }
                ?.copy(isDefault = name == default)
        }.sortedByDescending { it.isDefault }
    }

    /** The browser to offer first: Windows' default when it is one we can use. */
    fun preferred(): Browser? = installed().firstOrNull()

    /** Which of the known browsers opens web links, from Windows' own setting; null if another. */
    private fun defaultBrowserName(): String? = runCatching {
        val process = ProcessBuilder(
            "reg", "query",
            "HKCU\\Software\\Microsoft\\Windows\\Shell\\Associations\\UrlAssociations\\https\\UserChoice",
            "/v", "ProgId",
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        process.waitFor(5, TimeUnit.SECONDS)
        val progId = output.lineSequence().firstOrNull { "ProgId" in it }?.trim()?.split(Regex("\\s+"))?.lastOrNull().orEmpty()
        when {
            progId.startsWith("ChromeHTML", ignoreCase = true) -> "Chrome"
            progId.startsWith("BraveHTML", ignoreCase = true) -> "Brave"
            progId.startsWith("MSEdgeHTM", ignoreCase = true) -> "Edge"
            progId.startsWith("VivaldiHTM", ignoreCase = true) -> "Vivaldi"
            else -> null
        }
    }.getOrNull()

    /**
     * "I've signed in": closes the sign-in window the way its own close button would, so the
     * browser saves the session before TuneTable reads it. For a browser that keeps running
     * after its window is closed, or a window someone left open.
     */
    fun finish() {
        val profile = signingInProfile ?: return
        finishRequestedAt = System.currentTimeMillis()
        if (DesktopPlatform.isWindows) {
            browserProcesses(profile).forEach { pid -> taskkill(pid, force = false) }
        } else {
            runCatching { signingIn?.destroy() }
        }
    }

    /** Every process running with [profile] as its data folder, plus the window we launched. */
    private fun browserProcesses(profile: Path): Set<Long> {
        val pids = mutableSetOf<Long>()
        signingIn?.takeIf { it.isAlive }?.let { pids += it.pid() }
        runCatching {
            val folder = profile.toAbsolutePath().toString().replace("'", "''")
            val process = ProcessBuilder(
                "powershell", "-NoProfile", "-NonInteractive", "-Command",
                "Get-CimInstance Win32_Process | Where-Object { \$_.CommandLine -like '*$folder*' } | " +
                    "ForEach-Object { \$_.ProcessId }",
            ).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            process.waitFor(10, TimeUnit.SECONDS)
            output.lineSequence().mapNotNull { it.trim().toLongOrNull() }.forEach { pids += it }
        }
        return pids
    }

    private fun taskkill(pid: Long, force: Boolean) {
        runCatching {
            val arguments = listOf("taskkill", "/PID", pid.toString(), "/T") + if (force) listOf("/F") else emptyList()
            ProcessBuilder(arguments)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
                .waitFor(5, TimeUnit.SECONDS)
        }
    }

    /** Opens [browser] normally for sign-in, then reads the finished session in a headless pass. */
    suspend fun capture(browser: Browser): String =
        session(browser, MUSIC_URL, "YouTube Music") { cdp ->
            cdp.cookieHeader("youtube.com").takeIf(DesktopBrowserCookies::hasSigningSecret)
        }

    /**
     * Spotify's `sp_dc` cookie, from a sign-in in [browser]: what Spotify Canvas reads with, as
     * the phone's "Sign in with Spotify" does in its WebView.
     */
    suspend fun captureSpotify(browser: Browser): String =
        session(browser, SPOTIFY_LOGIN_URL, "Spotify") { cdp ->
            cdp.cookies("spotify.com")["sp_dc"]?.takeIf(String::isNotBlank)
        }

    /**
     * A Spotify access token minted by Spotify's web player itself, read from a hidden browser
     * with [spDc] applied: the raw `/api/token` answer, or null when there is no browser to use
     * or nothing turned up in time.
     *
     * Spotify turns away tokens a client mints on its own (a forged one gets a 200, then a 429
     * from every API it is shown to), so, like the phone's hidden WebView, this lets the real
     * page mint one and reads it off the page's own request.
     */
    suspend fun spotifyToken(spDc: String): String? {
        val browser = preferred() ?: return null
        val profile = environmentPath("LOCALAPPDATA", "AppData/Local")
            .resolve("TuneTable")
            .resolve("Spotify Player")
            .resolve(browser.name)
        return harvestSpotifyToken(browser.executable, profile, spDc)
    }

    /** [spotifyToken] with [executable] and [profile] given, so it can be tried on any Chromium. */
    internal suspend fun harvestSpotifyToken(
        executable: Path,
        profile: Path,
        spDc: String,
        acceptAnonymous: Boolean = false,
    ): String? = withContext(kotlinx.coroutines.Dispatchers.IO) {
        Files.createDirectories(profile)
        val portFile = profile.resolve(DEVTOOLS_ACTIVE_PORT)
        Files.deleteIfExists(portFile)
        val process = ProcessBuilder(
            executable.toString(),
            "--user-data-dir=${profile.toAbsolutePath()}",
            "--headless=new",
            "--disable-background-mode",
            "--no-first-run",
            "--no-default-browser-check",
            "--mute-audio",
            "--remote-debugging-port=0",
            "--remote-debugging-address=127.0.0.1",
            "about:blank",
        )
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        var cdp: DevTools? = null
        try {
            cdp = DevTools(waitForEndpoint(portFile, process))
            // The player keeps a live token in its storage and skips asking for a new one, which
            // would leave the hook nothing to see: clear Spotify's storage first.
            SPOTIFY_ORIGINS.forEach { origin ->
                runCatching {
                    cdp.command("Storage.clearDataForOrigin", buildJsonObject {
                        put("origin", origin)
                        put("storageTypes", "local_storage,indexeddb,cache_storage,service_workers")
                    })
                }
            }
            cdp.command("Storage.setCookies", buildJsonObject {
                put("cookies", kotlinx.serialization.json.buildJsonArray {
                    add(buildJsonObject {
                        put("name", "sp_dc")
                        put("value", spDc)
                        put("domain", ".spotify.com")
                        put("path", "/")
                        put("secure", true)
                        put("httpOnly", true)
                    })
                })
            })
            val target = cdp.command("Target.createTarget", buildJsonObject { put("url", "about:blank") })
                .result("targetId") ?: return@withContext null
            val session = cdp.command("Target.attachToTarget", buildJsonObject {
                put("targetId", target)
                put("flatten", true)
            }).result("sessionId") ?: return@withContext null
            // A headless browser names itself in its user agent; the player is shown an ordinary one.
            cdp.command("Browser.getVersion").result("userAgent")
                ?.replace("HeadlessChrome", "Chrome")
                ?.let { agent ->
                    runCatching {
                        cdp.command("Network.setUserAgentOverride", buildJsonObject { put("userAgent", agent) }, session)
                    }
                }
            cdp.command("Page.enable", sessionId = session)
            cdp.command("Page.addScriptToEvaluateOnNewDocument", buildJsonObject {
                put("source", spotifyTokenHook(acceptAnonymous))
            }, session)
            cdp.command("Page.navigate", buildJsonObject { put("url", SPOTIFY_PLAYER_URL) }, session)
            repeat(TOKEN_POLLS) {
                delay(TOKEN_POLL_MS)
                val found = runCatching {
                    cdp.command("Runtime.evaluate", buildJsonObject {
                        put("expression", "(location.hostname === 'open.spotify.com' && window.__tunetableToken) || ''")
                        put("returnByValue", true)
                    }, session)["result"]?.jsonObject?.get("result")?.jsonObject?.get("value")?.jsonPrimitive?.content
                }.getOrNull()
                if (!found.isNullOrBlank()) return@withContext found
            }
            null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            DesktopTrackLog.log("spotify: the hidden player gave no token: ${failure.message}")
            null
        } finally {
            cdp?.closeBrowser()
            process.stop()
        }
    }

    /** The `/api/token` answer the page gets, kept on the page for [harvestSpotifyToken] to read. */
    private fun spotifyTokenHook(acceptAnonymous: Boolean): String = """
        (function () {
          if (window.__tunetableTokenHook) return;
          window.__tunetableTokenHook = true;
          var keep = function (body) {
            try {
              var answer = JSON.parse(body);
              if (!answer || !answer.accessToken) return;
              if (answer.isAnonymous && !$acceptAnonymous) return;
              window.__tunetableToken = body;
            } catch (e) {}
          };
          var isToken = function (u) {
            try { return String(u).indexOf('/api/token') !== -1; } catch (e) { return false; }
          };
          var origFetch = window.fetch;
          if (origFetch) {
            window.fetch = function (input, init) {
              var url = (input && input.url) ? input.url : input;
              var result = origFetch.apply(this, arguments);
              if (isToken(url)) {
                try {
                  result.then(function (res) {
                    res.clone().text().then(keep).catch(function () {});
                  }).catch(function () {});
                } catch (e) {}
              }
              return result;
            };
          }
          var origOpen = XMLHttpRequest.prototype.open;
          XMLHttpRequest.prototype.open = function (method, url) {
            this.__tunetableUrl = url;
            return origOpen.apply(this, arguments);
          };
          var origSend = XMLHttpRequest.prototype.send;
          XMLHttpRequest.prototype.send = function () {
            var xhr = this;
            try {
              xhr.addEventListener('load', function () {
                if (isToken(xhr.__tunetableUrl)) { try { keep(xhr.responseText); } catch (e) {} }
              });
            } catch (e) {}
            return origSend.apply(this, arguments);
          };
        })();
    """.trimIndent()

    private fun JsonObject.result(name: String): String? =
        this["result"]?.jsonObject?.get(name)?.jsonPrimitive?.content

    /**
     * The sign-in itself: [startUrl] in an ordinary window of [browser], then, once that window
     * is closed (or Continue pressed), the same profile headless for [read] to find the session
     * in. [what] names the service in the error when no session turns up.
     */
    private suspend fun session(
        browser: Browser,
        startUrl: String,
        what: String,
        read: (DevTools) -> String?,
    ): String = withContext(kotlinx.coroutines.Dispatchers.IO) {
        val profile = environmentPath("LOCALAPPDATA", "AppData/Local")
            .resolve("TuneTable")
            .resolve("Browser Sign In")
            .resolve(browser.name)
        Files.createDirectories(profile)
        val portFile = profile.resolve(DEVTOOLS_ACTIVE_PORT)
        Files.deleteIfExists(portFile)

        var signInProcess: Process? = launch(
            browser,
            profile,
            "--disable-background-mode",
            "--no-first-run",
            "--no-default-browser-check",
            "--new-window",
            startUrl,
        )
        var captureProcess: Process? = null
        var cdp: DevTools? = null
        try {
            // Google sees an ordinary browser launch here. The close is the listener's explicit
            // signal that login is finished and the cookie database has been flushed to disk.
            // The profile's lock file says whether the browser is still running, even when the
            // process launched first handed the window to another one (Edge does) or [finish]
            // asked it to close.
            signingIn = signInProcess
            signingInProfile = profile
            finishRequestedAt = 0L
            while (signInProcess?.isAlive == true || browserRunning(profile)) {
                // Continue was pressed and the browser is still there some seconds later (a
                // background process with no window to close): end it outright.
                val asked = finishRequestedAt
                if (asked != 0L && System.currentTimeMillis() - asked > FINISH_GRACE_MS && DesktopPlatform.isWindows) {
                    browserProcesses(profile).forEach { pid -> taskkill(pid, force = true) }
                    finishRequestedAt = System.currentTimeMillis()
                }
                delay(BROWSER_CLOSE_POLL_MS)
            }
            signingIn = null
            signInProcess = null
            Files.deleteIfExists(portFile)

            val readerProcess = launch(
                browser,
                profile,
                "--headless=new",
                "--disable-background-mode",
                "--remote-debugging-port=0",
                "--remote-debugging-address=127.0.0.1",
                "about:blank",
            )
            captureProcess = readerProcess
            val endpoint = waitForEndpoint(portFile, readerProcess)
            cdp = DevTools(endpoint)
            repeat(CAPTURE_POLLS) {
                runCatching { read(cdp) }.getOrNull()?.let { return@withContext it }
                delay(POLL_INTERVAL_MS)
            }
            error("${browser.name} has no signed-in $what session. Try again, and close the window (or press Continue) only once $what shows your account.")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } finally {
            signingIn = null
            signingInProfile = null
            finishRequestedAt = 0L
            cdp?.closeBrowser()
            signInProcess?.stop()
            captureProcess?.stop()
        }
    }

    /**
     * Whether a browser still has [profile] open. Chromium holds a `lockfile` in the profile
     * folder while it runs and Windows won't delete a file that is open, so a successful delete
     * means nothing is using the profile any more.
     */
    private fun browserRunning(profile: Path): Boolean {
        val lock = profile.resolve("lockfile")
        if (!Files.exists(lock)) return false
        return runCatching { Files.delete(lock) }.isFailure
    }

    private fun launch(browser: Browser, profile: Path, vararg arguments: String): Process =
        ProcessBuilder(
            browser.executable.toString(),
            "--user-data-dir=${profile.toAbsolutePath()}",
            *arguments,
        )
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()

    private fun Process.stop() {
        descendants().forEach { child -> runCatching { child.destroy() } }
        runCatching { destroy() }
    }

    private suspend fun waitForEndpoint(portFile: Path, process: Process): URI {
        repeat(STARTUP_POLLS) {
            val lines = runCatching { Files.readAllLines(portFile) }.getOrNull()
            if (lines != null && lines.size >= 2) {
                val port = lines[0].trim().toIntOrNull()
                val path = lines[1].trim()
                if (port != null && path.startsWith("/")) return URI("ws://127.0.0.1:$port$path")
            }
            if (!process.isAlive) error("The browser closed before it could be read.")
            delay(STARTUP_POLL_MS)
        }
        error("Could not connect to ${portFile.parent.fileName}. Close its other sign-in window and try again.")
    }

    private fun candidate(name: String, path: Path): Browser? =
        path.takeIf(Files::isRegularFile)?.let { Browser(name, it) }

    private fun environmentPath(variable: String, fallback: String): Path =
        System.getenv(variable)?.takeIf(String::isNotBlank)?.let(Paths::get)
            ?: Paths.get(System.getProperty("user.home")).resolve(fallback)

    /** A minimal request/response client for the browser-level Chrome DevTools Protocol socket. */
    private class DevTools(endpoint: URI) : WebSocket.Listener {
        private val sequence = AtomicInteger()
        private val waiting = ConcurrentHashMap<Int, CompletableFuture<JsonObject>>()
        private val text = StringBuilder()
        private val socket: WebSocket = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build()
            .newWebSocketBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .buildAsync(endpoint, this)
            .get(10, TimeUnit.SECONDS)

        override fun onOpen(webSocket: WebSocket) {
            webSocket.request(1)
        }

        override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
            text.append(data)
            if (last) {
                val message = runCatching { json.parseToJsonElement(text.toString()).jsonObject }.getOrNull()
                text.setLength(0)
                val id = message?.get("id")?.jsonPrimitive?.content?.toIntOrNull()
                if (id != null) waiting.remove(id)?.complete(message)
            }
            webSocket.request(1)
            return null
        }

        override fun onError(webSocket: WebSocket, error: Throwable) {
            waiting.values.forEach { it.completeExceptionally(error) }
            waiting.clear()
        }

        fun command(method: String, params: JsonObject? = null, sessionId: String? = null): JsonObject {
            val id = sequence.incrementAndGet()
            val response = CompletableFuture<JsonObject>()
            waiting[id] = response
            val request = buildJsonObject {
                put("id", id)
                put("method", method)
                if (params != null) put("params", params)
                if (sessionId != null) put("sessionId", sessionId)
            }
            try {
                socket.sendText(request.toString(), true).get(10, TimeUnit.SECONDS)
                val message = response.get(10, TimeUnit.SECONDS)
                message["error"]?.let { error(it.toString()) }
                return message
            } finally {
                waiting.remove(id)
            }
        }

        /** Every cookie the profile holds for [site] and its subdomains, by name. */
        fun cookies(site: String): Map<String, String> {
            val cookies = command("Storage.getCookies")["result"]
                ?.jsonObject
                ?.get("cookies")
                ?.jsonArray
                .orEmpty()
            val jar = LinkedHashMap<String, String>()
            cookies.forEach { element ->
                val cookie = element.jsonObject
                val domain = cookie["domain"]?.jsonPrimitive?.content.orEmpty().removePrefix(".")
                if (domain != site && !domain.endsWith(".$site")) return@forEach
                val name = cookie["name"]?.jsonPrimitive?.content.orEmpty()
                val value = cookie["value"]?.jsonPrimitive?.content.orEmpty()
                if (name.isNotBlank() && value.isNotBlank()) jar[name] = value
            }
            return jar
        }

        fun cookieHeader(site: String): String =
            cookies(site).entries.joinToString("; ") { "${it.key}=${it.value}" }

        fun closeBrowser() {
            val request = buildJsonObject {
                put("id", sequence.incrementAndGet())
                put("method", "Browser.close")
            }
            runCatching { socket.sendText(request.toString(), true).get(2, TimeUnit.SECONDS) }
            runCatching { socket.abort() }
        }
    }

    private const val MUSIC_URL = "https://music.youtube.com/"
    private const val SPOTIFY_LOGIN_URL = "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F"
    private const val DEVTOOLS_ACTIVE_PORT = "DevToolsActivePort"
    private const val SPOTIFY_PLAYER_URL = "https://open.spotify.com/"
    private val SPOTIFY_ORIGINS = listOf("https://open.spotify.com", "https://accounts.spotify.com")
    private const val TOKEN_POLLS = 50
    private const val TOKEN_POLL_MS = 500L
    private const val STARTUP_POLLS = 200
    private const val STARTUP_POLL_MS = 100L
    private const val BROWSER_CLOSE_POLL_MS = 250L
    private const val FINISH_GRACE_MS = 8_000L
    private const val CAPTURE_POLLS = 15
    private const val POLL_INTERVAL_MS = 1_000L
}
