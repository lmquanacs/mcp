package dev.mcp.client;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.mcp.client.model.CallToolResult;
import dev.mcp.client.model.CompleteResult;
import dev.mcp.client.model.CompletionRef;
import dev.mcp.client.model.Discovery;
import dev.mcp.client.model.GetPromptResult;
import dev.mcp.client.model.Implementation;
import dev.mcp.client.model.Prompt;
import dev.mcp.client.model.ReadResourceResult;
import dev.mcp.client.model.Resource;
import dev.mcp.client.model.ResourceTemplate;
import dev.mcp.client.model.Tool;
import dev.mcp.client.transport.HttpJsonRpcClient;

/**
 * A typed MCP client for the Streamable HTTP binding, built directly on
 * {@code java.net.http.HttpClient} and Jackson rather than the MCP Java SDK. Each public
 * method is one JSON-RPC round trip; see {@link HttpJsonRpcClient} for the wire mechanics.
 *
 * <p>
 * There is no {@code initialize} handshake in protocol version
 * {@value HttpJsonRpcClient#PROTOCOL_VERSION}: every request declares its own protocol
 * version and capabilities. {@link #discover()} is optional but convenient — it is a single
 * call that reports the server's supported versions, capabilities and identity up front.
 */
public final class McpClient {

	private static final String CLIENT_NAME = "mcp-demo-client";

	private static final String CLIENT_VERSION = "0.1.0";

	private static final String META_SERVER_INFO = "io.modelcontextprotocol/serverInfo";

	private final HttpJsonRpcClient rpc;

	private final ObjectMapper mapper;

	public McpClient(URI endpoint) {
		this(endpoint, HttpClient.newHttpClient());
	}

	public McpClient(URI endpoint, HttpClient httpClient) {
		this.mapper = new ObjectMapper();
		this.rpc = new HttpJsonRpcClient(httpClient, endpoint, mapper, new Implementation(CLIENT_NAME, null, CLIENT_VERSION));
	}

	public Discovery discover() throws IOException, InterruptedException {
		JsonNode result = rpc.call("server/discover", null, null);
		List<String> supportedVersions = mapper.convertValue(result.path("supportedVersions"),
				new TypeReference<List<String>>() {
				});
		@SuppressWarnings("unchecked")
		Map<String, Object> capabilities = mapper.convertValue(result.path("capabilities"), Map.class);
		String instructions = result.path("instructions").asText(null);
		Implementation serverInfo = mapper.treeToValue(result.path("_meta").path(META_SERVER_INFO),
				Implementation.class);
		return new Discovery(supportedVersions, capabilities, instructions, serverInfo);
	}

	public List<Tool> listTools() throws IOException, InterruptedException {
		return readList(rpc.call("tools/list", null, null), "tools", Tool.class);
	}

	public CallToolResult callTool(String name, Map<String, Object> arguments) throws IOException, InterruptedException {
		Map<String, Object> params = Map.of("name", name, "arguments", arguments == null ? Map.of() : arguments);
		return read(rpc.call("tools/call", params, name), CallToolResult.class);
	}

	public List<Resource> listResources() throws IOException, InterruptedException {
		return readList(rpc.call("resources/list", null, null), "resources", Resource.class);
	}

	public List<ResourceTemplate> listResourceTemplates() throws IOException, InterruptedException {
		return readList(rpc.call("resources/templates/list", null, null), "resourceTemplates", ResourceTemplate.class);
	}

	public ReadResourceResult readResource(String uri) throws IOException, InterruptedException {
		return read(rpc.call("resources/read", Map.of("uri", uri), uri), ReadResourceResult.class);
	}

	public List<Prompt> listPrompts() throws IOException, InterruptedException {
		return readList(rpc.call("prompts/list", null, null), "prompts", Prompt.class);
	}

	public GetPromptResult getPrompt(String name, Map<String, Object> arguments) throws IOException, InterruptedException {
		Map<String, Object> params = Map.of("name", name, "arguments", arguments == null ? Map.of() : arguments);
		return read(rpc.call("prompts/get", params, name), GetPromptResult.class);
	}

	public CompleteResult complete(CompletionRef ref, String argumentName, String argumentValue)
			throws IOException, InterruptedException {
		Map<String, Object> params = Map.of("ref", ref, "argument", Map.of("name", argumentName, "value", argumentValue));
		return read(rpc.call("completion/complete", params, null), CompleteResult.class);
	}

	private <T> T read(JsonNode node, Class<T> type) throws IOException {
		return mapper.treeToValue(node, type);
	}

	private <T> List<T> readList(JsonNode result, String arrayField, Class<T> type) throws IOException {
		List<T> items = new ArrayList<>();
		for (JsonNode element : result.path(arrayField)) {
			items.add(mapper.treeToValue(element, type));
		}
		return items;
	}

}
