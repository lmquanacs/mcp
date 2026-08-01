package dev.mcp.client.transport

import com.fasterxml.jackson.databind.JsonNode

/**
 * A JSON-RPC error object returned by the server, as opposed to a transport-level failure
 * (connection refused, non-2xx status, malformed body).
 */
class McpProtocolException(val code: Int, message: String, @Transient val data: JsonNode?) : RuntimeException(message)
