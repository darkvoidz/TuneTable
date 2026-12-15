package com.my.kizzy.gateway.entities

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class OAuthIdentifyTest {
    @Test
    fun socialSdkBitsMatchWhatTheSdkSends() {
        assertEquals(69680, OAuthIdentify.SOCIAL_SDK_CAPABILITIES)
        assertEquals(944508928, OAuthIdentify.SOCIAL_SDK_INTENTS)
    }

    @Test
    fun carriesOnlyTheShortFields() {
        val json = Json { encodeDefaults = true }.encodeToString(
            OAuthIdentify.serializer(),
            OAuthIdentify(token = "Bearer abc", properties = Properties(browser = "TuneTable", device = "d", os = "Android")),
        )
        val fields = Json.parseToJsonElement(json).jsonObject
        assertEquals(setOf("token", "capabilities", "intents", "properties"), fields.keys)
        assertEquals(69680, fields.getValue("capabilities").jsonPrimitive.int)
        assertFalse("client_state" in fields)
    }
}
