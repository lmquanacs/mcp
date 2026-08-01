package dev.mcp.client.model

/**
 * The result of `server/discover`, plus the server identity carried in the response's
 * `_meta` rather than the result body itself.
 */
data class Discovery(
    val supportedVersions: List<String> = emptyList(),
    val capabilities: Map<String, Any?> = emptyMap(),
    val instructions: String?,
    val serverInfo: Implementation,
)
