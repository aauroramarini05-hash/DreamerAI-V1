package com.example.api

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ChatCompletionRequest(
    val model: String,
    val messages: List<ChatMessageDto>,
    val tools: List<ToolDto>? = null,
    @Json(name = "tool_choice") val toolChoice: String? = null
)

@JsonClass(generateAdapter = true)
data class ChatMessageDto(
    val role: String, // "system", "user", "assistant", "tool"
    val content: String?,
    @Json(name = "tool_calls") val toolCalls: List<ToolCallDto>? = null,
    @Json(name = "tool_call_id") val toolCallId: String? = null,
    val name: String? = null
)

@JsonClass(generateAdapter = true)
data class ToolDto(
    val type: String = "function",
    val function: FunctionDto
)

@JsonClass(generateAdapter = true)
data class FunctionDto(
    val name: String,
    val description: String,
    val parameters: FunctionParametersDto
)

@JsonClass(generateAdapter = true)
data class FunctionParametersDto(
    val type: String = "object",
    val properties: Map<String, PropertyDto>,
    val required: List<String>? = null
)

@JsonClass(generateAdapter = true)
data class PropertyDto(
    val type: String,
    val description: String,
    val enum: List<String>? = null
)

@JsonClass(generateAdapter = true)
data class ToolCallDto(
    val id: String,
    val type: String = "function",
    val function: FunctionCallDto
)

@JsonClass(generateAdapter = true)
data class FunctionCallDto(
    val name: String,
    val arguments: String // JSON string containing key-value arguments
)

@JsonClass(generateAdapter = true)
data class ChatCompletionResponse(
    val id: String?,
    val choices: List<ChoiceDto>?,
    val usage: UsageDto?
)

@JsonClass(generateAdapter = true)
data class ChoiceDto(
    val index: Int?,
    val message: ChatMessageDto?,
    @Json(name = "finish_reason") val finishReason: String?
)

@JsonClass(generateAdapter = true)
data class UsageDto(
    @Json(name = "prompt_tokens") val promptTokens: Int?,
    @Json(name = "completion_tokens") val completionTokens: Int?,
    @Json(name = "total_tokens") val totalTokens: Int?
)
