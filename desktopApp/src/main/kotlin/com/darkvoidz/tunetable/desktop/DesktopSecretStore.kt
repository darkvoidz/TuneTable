package com.darkvoidz.tunetable.desktop

import com.darkvoidz.tunetable.desktop.secrets.SecretServiceApi
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.types.Variant

/**
 * The platform's own password store, for the credentials this app holds: the
 * Secret Service (GNOME Keyring, KWallet) on Linux, and on Windows the app's
 * preferences sealed with Windows' Data Protection API, so only this Windows
 * user on this PC can read them.
 */
internal object DesktopSecretStore {

    /** Plain-text transport. */
    private const val PLAIN = "plain"

    private const val DEFAULT_COLLECTION = "/org/freedesktop/secrets/aliases/default"

    /** Runs [block] with an open Secret Service session, or returns null. */
    private fun <T> withService(
        block: (DBusConnection, SecretServiceApi.Service, DBusPath) -> T?,
    ): T? = runCatching {
        DBusConnectionBuilder.forSessionBus().withShared(false).build().use { connection ->
            val service = connection.getRemoteObject(
                SecretServiceApi.BUS_NAME,
                SecretServiceApi.SERVICE_PATH,
                SecretServiceApi.Service::class.java,
            )
            val session = service.OpenSession(PLAIN, Variant("")).session
            block(connection, service, session)
        }
    }.getOrElse {
        DesktopTrackLog.log("secret store unavailable: ${it.message}")
        null
    }

    /** The first secret stored under [attributes], as bytes. */
    fun lookup(attributes: Map<String, String>): ByteArray? =
        if (DesktopPlatform.isWindows) WindowsStore.lookup(attributes) else serviceLookup(attributes)

    private fun serviceLookup(attributes: Map<String, String>): ByteArray? = withService { _, service, session ->
        val found = service.SearchItems(attributes)
        val items = buildList {
            addAll(found.unlocked)
            if (found.locked.isNotEmpty()) {
                runCatching { service.Unlock(found.locked) }.getOrNull()?.let { addAll(it.unlocked) }
            }
        }
        if (items.isEmpty()) return@withService null
        service.GetSecrets(items, session).values.firstOrNull()?.value
    }

    /** Stores [secret] under [attributes], replacing whatever was there. */
    fun store(label: String, attributes: Map<String, String>, secret: ByteArray): Boolean =
        if (DesktopPlatform.isWindows) WindowsStore.store(attributes, secret) else serviceStore(label, attributes, secret)

    private fun serviceStore(label: String, attributes: Map<String, String>, secret: ByteArray): Boolean =
        withService { connection, service, session ->
            val collection = runCatching { service.ReadAlias("default")?.path }
                .getOrNull()
                ?.takeIf { it.isNotBlank() && it != "/" }
                ?: DEFAULT_COLLECTION
            val properties = mapOf<String, Variant<*>>(
                "org.freedesktop.Secret.Item.Label" to Variant(label),
                "org.freedesktop.Secret.Item.Attributes" to Variant(attributes, "a{ss}"),
            )
            val item = connection.getRemoteObject(
                SecretServiceApi.BUS_NAME,
                collection,
                SecretServiceApi.Collection::class.java,
            )
            item.CreateItem(
                properties,
                SecretServiceApi.Secret(session, ByteArray(0), secret, "text/plain; charset=utf8"),
                true,
            )
            true
        } ?: false

    /** Forgets everything stored under [attributes]. */
    fun remove(attributes: Map<String, String>): Boolean =
        if (DesktopPlatform.isWindows) WindowsStore.remove(attributes) else serviceRemove(attributes)

    private fun serviceRemove(attributes: Map<String, String>): Boolean = withService { connection, service, _ ->
        val found = service.SearchItems(attributes)
        (found.unlocked + found.locked).forEach { path ->
            runCatching {
                connection.getRemoteObject(
                    SecretServiceApi.BUS_NAME,
                    path.path,
                    SecretServiceApi.Item::class.java,
                ).Delete()
            }
        }
        true
    } ?: false

    /** Whether a store is actually reachable, for the settings screen to say so. */
    fun isAvailable(): Boolean =
        if (DesktopPlatform.isWindows) WindowsStore.isAvailable() else withService { _, _, _ -> true } == true

    /** The preference a secret with these [attributes] is kept under on Windows. */
    internal fun windowsKey(attributes: Map<String, String>): String {
        val canonical = attributes.toSortedMap().entries.joinToString("\u0000") { "${it.key}=${it.value}" }
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return "secret_" + digest.take(16).joinToString("") { "%02x".format(it) }
    }

    /** Windows: each secret sealed with DPAPI for the current user, in the app's preferences. */
    private object WindowsStore {
        private val preferences get() = DesktopPersistence().preferences

        fun lookup(attributes: Map<String, String>): ByteArray? = runCatching {
            val sealed = DesktopPreferenceChunks.read(preferences, windowsKey(attributes))
                ?.takeIf { it.isNotBlank() } ?: return null
            DesktopWindowsCrypto.unprotect(java.util.Base64.getDecoder().decode(sealed))
        }.getOrNull()

        fun store(attributes: Map<String, String>, secret: ByteArray): Boolean = runCatching {
            val sealed = DesktopWindowsCrypto.protect(secret) ?: return false
            DesktopPreferenceChunks.write(preferences, windowsKey(attributes), java.util.Base64.getEncoder().encodeToString(sealed))
            true
        }.getOrDefault(false)

        fun remove(attributes: Map<String, String>): Boolean = runCatching {
            DesktopPreferenceChunks.remove(preferences, windowsKey(attributes))
            true
        }.getOrDefault(false)

        fun isAvailable(): Boolean = DesktopWindowsCrypto.protect(byteArrayOf(1)) != null
    }
}
