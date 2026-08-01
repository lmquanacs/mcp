package dev.mcp.client.model

import com.fasterxml.jackson.annotation.JsonIgnoreProperties

@JsonIgnoreProperties(ignoreUnknown = true)
data class GetPromptResult(val description: String?, val messages: List<PromptMessage> = emptyList())
