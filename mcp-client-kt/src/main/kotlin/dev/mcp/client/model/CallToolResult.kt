package dev.mcp.client.model

import com.fasterxml.jackson.annotation.JsonIgnoreProperties

@JsonIgnoreProperties(ignoreUnknown = true)
data class CallToolResult(
    val content: List<ContentBlock> = emptyList(),
    val structuredContent: Map<String, Any?>?,
    val isError: Boolean = false,
)
