package com.example.data.api

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class GrokChatRequest(
    val messages: List<GrokMessage>,
    val model: String = "grok-4", // "grok-beta" was retired; update if xAI renames the model
    val stream: Boolean = false,
    val temperature: Float = 0.7f
)

@JsonClass(generateAdapter = true)
data class GrokMessage(
    val role: String, // "system", "user", "assistant"
    val content: String
)

@JsonClass(generateAdapter = true)
data class GrokChatResponse(
    val choices: List<GrokChoice>?
)

@JsonClass(generateAdapter = true)
data class GrokChoice(
    val message: GrokMessage?
)
