package dev.mcp.client

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.registerKotlinModule
import dev.mcp.client.model.CallToolResult
import dev.mcp.client.model.CompleteResult
import dev.mcp.client.model.CompletionRef
import dev.mcp.client.model.Discovery
import dev.mcp.client.model.GetPromptResult
import dev.mcp.client.model.Implementation
import dev.mcp.client.model.Prompt
import dev.mcp.client.model.ReadResourceResult
import dev.mcp.client.model.Resource
import dev.mcp.client.model.ResourceTemplate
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
 */
class McpClient(endpoint: URI, httpClient: HttpClient = HttpClient.newHttpClient()) {

    private val mapper: ObjectMapper = ObjectMapper().registerKotlinModule()

    private val rpc: HttpJsonRpcClient =
        HttpJsonRpcClient(httpClient, endpoint, mapper, Implementation(CLIENT_NAME, null, CLIENT_VERSION))

    fun discover(): Discovery {
        val result = rpc.call("server/discover", null, null)
        val supportedVersions: List<String> = mapper.convertValue(result.path("supportedVersions"), List::class.java)
            .filterIsInstance<String>()
        val capabilities: Map<String, Any?> =
            mapper.convertValue(result.path("capabilities"), object : com.fasterxml.jackson.core.type.TypeReference<Map<String, Any?>>() {})
        val instructions = result.path("instructions").asText(null)
        val serverInfo = mapper.treeToValue(result.path("_meta").path(META_SERVER_INFO), Implementation::class.java)
        return Discovery(supportedVersions, capabilities, instructions, serverInfo)
    }

    fun listTools(): List<Tool> = readList(rpc.call("tools/list", null, null), "tools")

    fun callTool(name: String, arguments: Map<String, Any?>?): CallToolResult {
        val params = mapOf("name" to name, "arguments" to (arguments ?: emptyMap<String, Any?>()))
        return read(rpc.call("tools/call", params, name))
    }

    fun listResources(): List<Resource> = readList(rpc.call("resources/list", null, null), "resources")

    fun listResourceTemplates(): List<ResourceTemplate> =
        readList(rpc.call("resources/templates/list", null, null), "resourceTemplates")

    fun readResource(uri: String): ReadResourceResult = read(rpc.call("resources/read", mapOf("uri" to uri), uri))

    fun listPrompts(): List<Prompt> = readList(rpc.call("prompts/list", null, null), "prompts")

    fun getPrompt(name: String, arguments: Map<String, Any?>?): GetPromptResult {
        val params = mapOf("name" to name, "arguments" to (arguments ?: emptyMap<String, Any?>()))
        return read(rpc.call("prompts/get", params, name))
    }

    fun complete(ref: CompletionRef, argumentName: String, argumentValue: String): CompleteResult {
        val params = mapOf("ref" to ref, "argument" to mapOf("name" to argumentName, "value" to argumentValue))
        return read(rpc.call("completion/complete", params, null))
    }

    private inline fun <reified T> read(node: com.fasterxml.jackson.databind.JsonNode): T =
        mapper.treeToValue(node, T::class.java)

    private inline fun <reified T> readList(result: com.fasterxml.jackson.databind.JsonNode, arrayField: String): List<T> {
        val items = mutableListOf<T>()
        for (element in result.path(arrayField)) {
            items.add(mapper.treeToValue(element, T::class.java))
        }
        return items
    }

}
