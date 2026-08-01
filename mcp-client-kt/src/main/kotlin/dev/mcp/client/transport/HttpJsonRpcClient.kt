package dev.mcp.client.transport

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import dev.mcp.client.model.Implementation
import org.slf4j.LoggerFactory
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.atomic.AtomicLong

/**
 * A minimal JSON-RPC 2.0 transport over the JDK's own [HttpClient], speaking MCP
 * [PROTOCOL_VERSION]'s Streamable HTTP binding: every call is a single POST that mirrors
 * its protocol version, capabilities and (for named operations) target name into HTTP
 * headers, and answers with either a plain JSON body or a `text/event-stream` carrying one
 * `data:` event.
 *
 * This is deliberately not built on the MCP Java SDK's client — the SDK does not yet
 * implement this protocol revision (there is no `initialize` handshake, no session, and
 * every request carries its own metadata), so this class talks the wire format directly
 * with nothing but `java.net.http` and Jackson.
 */
class HttpJsonRpcClient(
    private val httpClient: HttpClient,
    private val endpoint: URI,
    private val mapper: ObjectMapper,
    private val clientInfo: Implementation?,
) {

    companion object {
        private val LOG = LoggerFactory.getLogger(HttpJsonRpcClient::class.java)

        const val PROTOCOL_VERSION = "2026-07-28"

        private const val META_PROTOCOL_VERSION = "io.modelcontextprotocol/protocolVersion"

        private const val META_CLIENT_CAPABILITIES = "io.modelcontextprotocol/clientCapabilities"

        private const val META_CLIENT_INFO = "io.modelcontextprotocol/clientInfo"

        /** Encodes a header value per the Streamable HTTP spec's Base64 sentinel format, if needed. */
        fun encodeHeaderValue(value: String): String {
            if (isPlainAsciiHeaderSafe(value) && !value.startsWith("=?base64?")) {
                return value
            }
            val encoded = Base64.getEncoder().encodeToString(value.toByteArray(StandardCharsets.UTF_8))
            return "=?base64?$encoded?="
        }

        private fun isPlainAsciiHeaderSafe(value: String): Boolean {
            if (value.isEmpty() || value != value.trim()) {
                return false
            }
            for (c in value) {
                if (c < ' ' || c > '~') {
                    return false
                }
            }
            return true
        }
    }

    private val nextId = AtomicLong(1)

    /**
     * Sends a request and returns its `result` node, or throws on a JSON-RPC error.
     * [mcpName] is mirrored into the `Mcp-Name` header when the method requires one
     * (`tools/call`, `resources/read`, `prompts/get`); pass `null` otherwise.
     */
    fun call(method: String, params: Map<String, Any?>?, mcpName: String?): JsonNode {
        val id = nextId.getAndIncrement()
        val paramsNode = mapper.valueToTree<ObjectNode>(params ?: emptyMap<String, Any?>())
        val meta = paramsNode.putObject("_meta")
        meta.put(META_PROTOCOL_VERSION, PROTOCOL_VERSION)
        meta.putObject(META_CLIENT_CAPABILITIES)
        if (clientInfo != null) {
            meta.set<ObjectNode>(META_CLIENT_INFO, mapper.valueToTree(clientInfo))
        }

        val request = mapper.createObjectNode()
        request.put("jsonrpc", "2.0")
        request.put("id", id)
        request.put("method", method)
        request.set<ObjectNode>("params", paramsNode)

        val response = parseBody(send(request, method, mcpName))
        if (response.has("error")) {
            val error = response.get("error")
            throw McpProtocolException(error.path("code").asInt(), error.path("message").asText(), error.get("data"))
        }
        return response.path("result")
    }

    private fun send(request: ObjectNode, method: String, mcpName: String?): HttpResponse<String> {
        val body = mapper.writeValueAsString(request)
        val builder = HttpRequest.newBuilder(endpoint)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .header("MCP-Protocol-Version", PROTOCOL_VERSION)
            .header("Mcp-Method", method)
            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
        if (mcpName != null) {
            builder.header("Mcp-Name", encodeHeaderValue(mcpName))
        }

        LOG.debug("--> {}", body)
        val response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString())
        LOG.debug("<-- {} {}", response.statusCode(), response.body())
        // Deliberately not gated on status code: this server answers protocol-level
        // failures (unsupported version, header mismatch, unknown tool, ...) with a 4xx
        // status *and* a JSON-RPC error body, which callers should get as a
        // McpProtocolException, not a generic transport failure.
        return response
    }

    private fun parseBody(response: HttpResponse<String>): JsonNode {
        val body = response.body()
        if (body.isNullOrBlank()) {
            throw IOException("HTTP ${response.statusCode()} with an empty body from $endpoint")
        }
        val contentType = response.headers().firstValue("Content-Type").orElse("")
        return if (contentType.contains("text/event-stream")) parseSse(body) else mapper.readTree(body)
    }

    /** Streamable HTTP may answer with SSE; take the last `data:` event as the response. */
    private fun parseSse(body: String): JsonNode {
        var last: JsonNode? = null
        for (line in body.split(Regex("\\R"))) {
            val trimmed = line.trim()
            if (trimmed.startsWith("data:")) {
                val data = trimmed.substring("data:".length).trim()
                if (data.isNotEmpty()) {
                    last = mapper.readTree(data)
                }
            }
        }
        return last ?: throw IOException("SSE response carried no data event: $body")
    }

}
