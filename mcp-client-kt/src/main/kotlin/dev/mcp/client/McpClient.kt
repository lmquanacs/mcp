package dev.mcp.client

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.registerKotlinModule
import dev.mcp.client.model.CallToolResult
import dev.mcp.client.model.CompleteResult
import dev.mcp.client.model.CompletionRef
import dev.mcp.client.model.Discovery
import dev.mcp.client.model.GetPromptResult
import dev.mcp.client.model.Implementation
import dev.mcp.client.model.McpResponse
import dev.mcp.client.model.Prompt
import dev.mcp.client.model.ReadResourceResult
import dev.mcp.client.model.Resource
import dev.mcp.client.model.ResourceTemplate
import dev.mcp.client.model.ResponseMeta
import dev.mcp.client.model.Tool
import dev.mcp.client.transport.HttpJsonRpcClient
import java.net.URI
import java.net.http.HttpClient

private const val CLIENT_NAME = "mcp-demo-client"

private const val CLIENT_VERSION = "0.1.0"

private const val META_SERVER_INFO = "io.modelcontextprotocol/serverInfo"

/**
 * A typed MCP client for the Streamable HTTP binding, built directly on
 * [java.net.http.HttpClient] and Jackson rather than the MCP Java SDK. Each public method
 * is one JSON-RPC round trip; see [HttpJsonRpcClient] for the wire mechanics.
 *
 * There is no `initialize` handshake in protocol version [HttpJsonRpcClient.PROTOCOL_VERSION]:
 * every request declares its own protocol version and capabilities. [discover] is optional
 * but convenient — it is a single call that reports the server's supported versions,
 * capabilities and identity up front.
 *
 * Every JSON-RPC `result` this server sends carries a `resultType` and `_meta.serverInfo`
 * (plus `ttlMs`/`cacheScope` for the cacheable methods), not only `server/discover`'s. Every
 * method here returns that envelope alongside its payload as an [McpResponse], so none of it
 * is silently dropped.
 */
class McpClient(endpoint: URI, httpClient: HttpClient = HttpClient.newHttpClient()) {

    private val mapper: ObjectMapper = ObjectMapper().registerKotlinModule()

    private val rpc: HttpJsonRpcClient =
        HttpJsonRpcClient(httpClient, endpoint, mapper, Implementation(CLIENT_NAME, null, CLIENT_VERSION))

    fun discover(): McpResponse<Discovery> {
        val result = rpc.call("server/discover", null, null)
        val supportedVersions: List<String> = mapper.convertValue(result.path("supportedVersions"), List::class.java)
            .filterIsInstance<String>()
        val capabilities: Map<String, Any?> =
            mapper.convertValue(result.path("capabilities"), object : com.fasterxml.jackson.core.type.TypeReference<Map<String, Any?>>() {})
        val instructions = result.path("instructions").asText(null)
        val meta = readMeta(result)
        val discovery = Discovery(supportedVersions, capabilities, instructions, requireNotNull(meta.serverInfo))
        return McpResponse(discovery, meta)
    }

    fun listTools(): McpResponse<List<Tool>> = respondList(rpc.call("tools/list", null, null), "tools")

    fun callTool(name: String, arguments: Map<String, Any?>?): McpResponse<CallToolResult> {
        val params = mapOf("name" to name, "arguments" to (arguments ?: emptyMap<String, Any?>()))
        return respond(rpc.call("tools/call", params, name))
    }

    fun listResources(): McpResponse<List<Resource>> = respondList(rpc.call("resources/list", null, null), "resources")

    fun listResourceTemplates(): McpResponse<List<ResourceTemplate>> =
        respondList(rpc.call("resources/templates/list", null, null), "resourceTemplates")

    fun readResource(uri: String): McpResponse<ReadResourceResult> =
        respond(rpc.call("resources/read", mapOf("uri" to uri), uri))

    fun listPrompts(): McpResponse<List<Prompt>> = respondList(rpc.call("prompts/list", null, null), "prompts")

    fun getPrompt(name: String, arguments: Map<String, Any?>?): McpResponse<GetPromptResult> {
        val params = mapOf("name" to name, "arguments" to (arguments ?: emptyMap<String, Any?>()))
        return respond(rpc.call("prompts/get", params, name))
    }

    fun complete(ref: CompletionRef, argumentName: String, argumentValue: String): McpResponse<CompleteResult> {
        val params = mapOf("ref" to ref, "argument" to mapOf("name" to argumentName, "value" to argumentValue))
        return respond(rpc.call("completion/complete", params, null))
    }

    /** Parses the `resultType`/`_meta`/`ttlMs`/`cacheScope` envelope every result carries. */
    private fun readMeta(result: JsonNode): ResponseMeta {
        val metaNode = result.path("_meta")
        val serverInfo = if (metaNode.has(META_SERVER_INFO)) {
            mapper.treeToValue(metaNode.path(META_SERVER_INFO), Implementation::class.java)
        } else {
            null
        }
        val resultType = result.path("resultType").takeIf { it.isTextual }?.asText()
        val ttlMs = result.path("ttlMs").takeIf { it.isNumber }?.asLong()
        val cacheScope = result.path("cacheScope").takeIf { it.isTextual }?.asText()
        return ResponseMeta(resultType, serverInfo, ttlMs, cacheScope)
    }

    private inline fun <reified T> respond(result: JsonNode): McpResponse<T> =
        McpResponse(mapper.treeToValue(result, T::class.java), readMeta(result))

    private inline fun <reified T> respondList(result: JsonNode, arrayField: String): McpResponse<List<T>> {
        val items = mutableListOf<T>()
        for (element in result.path(arrayField)) {
            items.add(mapper.treeToValue(element, T::class.java))
        }
        return McpResponse(items, readMeta(result))
    }

}
