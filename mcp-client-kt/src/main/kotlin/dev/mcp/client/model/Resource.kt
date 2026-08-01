package dev.mcp.client.model

import com.fasterxml.jackson.annotation.JsonIgnoreProperties

@JsonIgnoreProperties(ignoreUnknown = true)
data class Resource(
    val uri: String,
    val name: String?,
    val title: String?,
    val description: String?,
    val mimeType: String?,
)
