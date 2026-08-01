package dev.mcp.client.model

import com.fasterxml.jackson.annotation.JsonIgnoreProperties

@JsonIgnoreProperties(ignoreUnknown = true)
data class PromptMessage(val role: String, val content: ContentBlock)
