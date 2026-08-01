package dev.mcp.client.model

import com.fasterxml.jackson.annotation.JsonIgnoreProperties

@JsonIgnoreProperties(ignoreUnknown = true)
data class ReadResourceResult(val contents: List<ResourceContents> = emptyList())
