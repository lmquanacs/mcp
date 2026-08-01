package dev.mcp.client.model

import com.fasterxml.jackson.annotation.JsonIgnoreProperties

@JsonIgnoreProperties(ignoreUnknown = true)
data class Tool(
    val name: String,
    val title: String?,
    val description: String?,
    val inputSchema: Map<String, Any?>?,
    val outputSchema: Map<String, Any?>?,
    val annotations: Map<String, Any?>?,
)
