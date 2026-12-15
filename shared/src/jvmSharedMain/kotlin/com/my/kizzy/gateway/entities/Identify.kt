package com.my.kizzy.gateway.entities

import com.my.kizzy.gateway.entities.presence.Presence
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Identify(
    @SerialName("capabilities")
    val capabilities: Int,
    @SerialName("compress")
    val compress: Boolean,
    @SerialName("largeThreshold")
    val largeThreshold: Int,
    @SerialName("properties")
    val properties: Properties,
    @SerialName("client_state")
    val clientState: ClientState = ClientState(),
    @SerialName("presence")
    val presence: Presence? = null,
    @SerialName("shard")
    val shard: List<Int> = listOf(0, 1),
    @SerialName("token")
    val token: String,
) {
    companion object {
        fun String.toIdentifyPayload(
            os: String = "Android",
            browser: String = "Discord Android",
            device: String = "Generic Android Device",
        ) = Identify(
            capabilities = 16381,
            compress = false,
            largeThreshold = 100,
            properties = Properties(
                os = os,
                browser = browser,
                device = device,
            ),
            presence = Presence(
                status = "online",
                since = 0,
                activities = emptyList(),
                afk = false,
            ),
            token = this,
        )
    }
}

/**
 * IDENTIFY for an OAuth key ("Bearer …") rather than an account's own token —
 * the short form Discord's Social SDK sends. A key limited to
 * `sdk.social_layer_presence` can't open the full client session [Identify]
 * describes, and Discord turns it away or leaves it unable to show presence.
 */
@Serializable
data class OAuthIdentify(
    @SerialName("token")
    val token: String,
    @SerialName("capabilities")
    val capabilities: Int = SOCIAL_SDK_CAPABILITIES,
    @SerialName("intents")
    val intents: Int = SOCIAL_SDK_INTENTS,
    @SerialName("properties")
    val properties: Properties,
) {
    companion object {
        /** Bits 4, 5, 12 and 16, as the Social SDK sends them. */
        const val SOCIAL_SDK_CAPABILITIES = (1 shl 4) or (1 shl 5) or (1 shl 12) or (1 shl 16)

        /** Bits 12, 18, 19, 22, 27, 28 and 29, as the Social SDK sends them. */
        const val SOCIAL_SDK_INTENTS = (1 shl 12) or (1 shl 18) or (1 shl 19) or (1 shl 22) or
            (1 shl 27) or (1 shl 28) or (1 shl 29)
    }
}

@Serializable
data class ClientState(
    @SerialName("guild_versions")
    val guildVersions: Map<String, String> = emptyMap(),
    @SerialName("highest_last_message_id")
    val highestLastMessageId: String = "0",
    @SerialName("read_state_version")
    val readStateVersion: Int = 0,
    @SerialName("user_guild_settings_version")
    val userGuildSettingsVersion: Int = -1,
    @SerialName("user_settings_version")
    val userSettingsVersion: Int = -1,
    @SerialName("private_channels_version")
    val privateChannelsVersion: String = "0",
    @SerialName("api_code_version")
    val apiCodeVersion: Int = 0,
)

@Serializable
data class Properties(
    @SerialName("browser")
    val browser: String,
    @SerialName("device")
    val device: String,
    @SerialName("os")
    val os: String,
)
