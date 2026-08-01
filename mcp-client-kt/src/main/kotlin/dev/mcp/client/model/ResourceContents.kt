package dev.mcp.client.model

import com.fasterxml.jackson.annotation.JsonIgnoreProperties

/** One entry of a `resources/read` result: either `text` or base64 `blob`. */
@JsonIgnoreProperties(ignoreUnknown = true)
data class ResourceContents(val uri: String?, val mimeType: String?, val text: String?, val blob: String?)
