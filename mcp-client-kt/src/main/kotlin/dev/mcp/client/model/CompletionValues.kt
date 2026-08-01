package dev.mcp.client.model

import com.fasterxml.jackson.annotation.JsonIgnoreProperties

@JsonIgnoreProperties(ignoreUnknown = true)
data class CompletionValues(val values: List<String> = emptyList(), val total: Int?, val hasMore: Boolean?)
