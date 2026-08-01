package dev.mcp.client.model

/**
 * The envelope every JSON-RPC `result` carries alongside its payload: `resultType` and
 * `_meta.serverInfo` on every response, plus `ttlMs`/`cacheScope` on responses from
 * cacheable methods (`server/discover`, `tools/list`, `resources/list`,
 * `resources/templates/list`, `resources/read`, `prompts/list`) — absent on the
 * non-cacheable ones (`tools/call`, `prompts/get`, `completion/complete`).
 */
data class ResponseMeta(
    val resultType: String?,
    val serverInfo: Implementation?,
    val ttlMs: Long?,
    val cacheScope: String?,
)

/** A JSON-RPC result paired with the [ResponseMeta] that came with it. */
data class McpResponse<T>(val value: T, val meta: ResponseMeta)
