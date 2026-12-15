package com.my.kizzy.gateway.entities

import com.my.kizzy.gateway.entities.presence.Presence
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * IDENTIFY for an OAuth key ("Bearer …"), the short form Discord's Social SDK
 * sends. The key is limited to `sdk.social_layer_presence`: it can show what's
 * playing and nothing else on the account.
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
data class Properties(
    @SerialName("browser")
    val browser: String,
    @SerialName("device")
    val device: String,
    @SerialName("os")
    val os: String,
)
