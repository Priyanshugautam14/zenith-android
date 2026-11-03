package com.example.data.api

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class GenerateContentRequest(
    val contents: List<Content>,
    val generationConfig: GenerationConfig? = null,
    val systemInstruction: Content? = null
)

@JsonClass(generateAdapter = true)
data class Content(
    val parts: List<Part>,
    val role: String? = null // "user" or "model" for multi-turn chat; null for single-shot prompts
)

@JsonClass(generateAdapter = true)
data class Part(
    val text: String? = null,
    val inlineData: InlineData? = null
)

@JsonClass(generateAdapter = true)
data class InlineData(
    val mimeType: String,
    val data: String
)

@JsonClass(generateAdapter = true)
data class GenerationConfig(
    val responseMimeType: String? = null,
    val temperature: Float? = null,
    val topP: Float? = null,
    val topK: Int? = null
)

@JsonClass(generateAdapter = true)
data class GenerateContentResponse(
    val candidates: List<Candidate>?
)

@JsonClass(generateAdapter = true)
data class Candidate(
    val content: ContentResponse?
)

@JsonClass(generateAdapter = true)
data class ContentResponse(
    val parts: List<PartResponse>?
)

@JsonClass(generateAdapter = true)
data class PartResponse(
    val text: String?
)

// Our custom structured response parsed from the Gemini response text
@JsonClass(generateAdapter = true)
data class TransactionAnalysisResult(
    val type: String, // "Expense" or "Income"
    val amount: Double,
    val categoryOrSource: String,
    val account: String, // "Bank", "Emergency Fund", "Cash"
    val description: String,
    val date: String, // YYYY-MM-DD
    val time: String, // HH:MM
    val explanation: String
)
