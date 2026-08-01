package dev.mcp.workspace.transport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.mcp.workspace.config.ServerConfig;
import dev.mcp.workspace.core.FeatureCatalog;
import dev.mcp.workspace.core.FeatureContext;
import dev.mcp.workspace.core.Features;
import dev.mcp.workspace.fs.WorkspaceException;
import dev.mcp.workspace.protocol.CallToolResult;
import dev.mcp.workspace.protocol.CompleteResult;
import dev.mcp.workspace.protocol.CompletionRef;
import dev.mcp.workspace.protocol.DiscoverResult;
import dev.mcp.workspace.protocol.GetPromptResult;
import dev.mcp.workspace.protocol.Implementation;
import dev.mcp.workspace.protocol.ReadResourceResult;
import dev.mcp.workspace.resources.UriTemplateMatcher;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The MCP endpoint for the 2026-07-28 revision of the specification: a single stateless
 * POST handler. There is no {@code initialize} handshake and no session — every request
 * carries its own protocol version and capabilities in {@code params._meta}, mirrored into
 * HTTP headers, and every response is a plain JSON object (this server never needs an SSE
 * response stream, since no feature here is long-running or produces progress events).
 *
 * <p>
 * The MCP Java SDK does not yet implement this revision, so this class talks the wire
 * format directly with nothing but Jetty's servlet API and Jackson. {@link FeatureCatalog}
 * and the {@code dev.mcp.workspace.protocol} result types are the only things it shares with
 * the rest of the server.
 */
public final class McpServlet extends HttpServlet {

	private static final Logger LOG = LoggerFactory.getLogger(McpServlet.class);

	private static final String META_PROTOCOL_VERSION = "io.modelcontextprotocol/protocolVersion";

	private static final String META_CLIENT_CAPABILITIES = "io.modelcontextprotocol/clientCapabilities";

	private static final String META_SERVER_INFO = "io.modelcontextprotocol/serverInfo";

	private static final List<String> SUPPORTED_VERSIONS = List.of(ServerIdentity.PROTOCOL_VERSION);

	private final transient FeatureCatalog catalog;

	private final transient ObjectMapper json;

	private final transient ServerConfig config;

	private final transient Implementation serverInfo;

	public McpServlet(FeatureCatalog catalog, ObjectMapper json, ServerConfig config) {
		this.catalog = catalog;
		this.json = json;
		this.config = config;
		this.serverInfo = new Implementation(ServerIdentity.NAME, null, ServerIdentity.VERSION);
	}

	@Override
	protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
		JsonNode id = NullNode.getInstance();
		try {
			validateOrigin(req);
			JsonNode root = parseBody(req);
			id = validateEnvelope(root);
			String method = root.path("method").asText();
			JsonNode params = root.path("params");

			validateMeta(params);
			validateHeaders(req, method, params);

			ObjectNode result = dispatch(method, params);
			writeSuccess(resp, id, result);
		}
		catch (McpError e) {
			writeError(resp, id, e);
		}
		catch (RuntimeException e) {
			LOG.warn("Unhandled failure processing MCP request: {}", e.toString());
			writeError(resp, id, McpError.internalError(e.getMessage()));
		}
	}

	// --- request validation ---------------------------------------------------------

	/**
	 * DNS-rebinding protection: browsers are the only clients that send {@code Origin}, so
	 * a present-but-foreign value is rejected outright rather than trusted.
	 */
	private void validateOrigin(HttpServletRequest req) {
		String origin = req.getHeader("Origin");
		if (origin == null) {
			return;
		}
		boolean allowed = origin.equals("http://" + config.httpHost() + ":" + config.httpPort())
				|| origin.equals("http://localhost:" + config.httpPort())
				|| origin.equals("http://127.0.0.1:" + config.httpPort());
		if (!allowed) {
			throw new McpError(403, McpError.INVALID_REQUEST, "Origin not allowed: " + origin, null);
		}
	}

	private JsonNode parseBody(HttpServletRequest req) throws IOException {
		try {
			JsonNode root = json.readTree(req.getInputStream());
			if (root == null || root.isMissingNode() || root.isNull()) {
				throw McpError.parseError("Request body must not be empty");
			}
			return root;
		}
		catch (com.fasterxml.jackson.core.JsonParseException e) {
			throw McpError.parseError("Malformed JSON: " + e.getOriginalMessage());
		}
	}

	/** Checks base JSON-RPC shape and returns the request id (never a notification here). */
	private JsonNode validateEnvelope(JsonNode root) {
		if (!root.isObject()) {
			throw McpError.invalidRequest("Request body must be a JSON object");
		}
		if (!"2.0".equals(root.path("jsonrpc").asText())) {
			throw McpError.invalidRequest("Missing or invalid \"jsonrpc\" field");
		}
		if (!root.path("method").isTextual()) {
			throw McpError.invalidRequest("Missing or invalid \"method\" field");
		}
		JsonNode id = root.path("id");
		if (id.isMissingNode() || id.isNull()) {
			// This revision defines no client-to-server notifications over Streamable HTTP.
			throw McpError.invalidRequest("Notifications are not accepted on this endpoint");
		}
		return id;
	}

	/** Body-level check: every request's {@code params._meta} must declare version and capabilities. */
	private void validateMeta(JsonNode params) {
		JsonNode meta = params.path("_meta");
		if (!meta.path(META_PROTOCOL_VERSION).isTextual()) {
			throw McpError.invalidParams("params._meta['" + META_PROTOCOL_VERSION + "'] is required");
		}
		if (!meta.path(META_CLIENT_CAPABILITIES).isObject()) {
			throw McpError.invalidParams("params._meta['" + META_CLIENT_CAPABILITIES + "'] is required");
		}
	}

	/** Header-level checks: headers must be present and mirror the body exactly. */
	private void validateHeaders(HttpServletRequest req, String method, JsonNode params) {
		String protocolVersion = params.path("_meta").path(META_PROTOCOL_VERSION).asText();

		String versionHeader = req.getHeader("MCP-Protocol-Version");
		if (versionHeader == null) {
			throw McpError.headerMismatch("Missing required header: MCP-Protocol-Version");
		}
		if (!versionHeader.equals(protocolVersion)) {
			throw McpError.headerMismatch("MCP-Protocol-Version header '" + versionHeader
					+ "' does not match body value '" + protocolVersion + "'");
		}

		String methodHeader = req.getHeader("Mcp-Method");
		if (methodHeader == null) {
			throw McpError.headerMismatch("Missing required header: Mcp-Method");
		}
		if (!methodHeader.equals(method)) {
			throw McpError.headerMismatch(
					"Mcp-Method header '" + methodHeader + "' does not match body value '" + method + "'");
		}

		String expectedName = switch (method) {
			case "tools/call", "prompts/get" -> params.path("name").asText(null);
			case "resources/read" -> params.path("uri").asText(null);
			default -> null;
		};
		if (expectedName != null) {
			String nameHeader = decodeHeaderValue(req.getHeader("Mcp-Name"));
			if (nameHeader == null) {
				throw McpError.headerMismatch("Missing required header: Mcp-Name");
			}
			if (!nameHeader.equals(expectedName)) {
				throw McpError.headerMismatch(
						"Mcp-Name header '" + nameHeader + "' does not match body value '" + expectedName + "'");
			}
		}

		if (!SUPPORTED_VERSIONS.contains(protocolVersion)) {
			throw McpError.unsupportedProtocolVersion(protocolVersion, SUPPORTED_VERSIONS);
		}
	}

	private static String decodeHeaderValue(String value) {
		if (value != null && value.startsWith("=?base64?") && value.endsWith("?=")) {
			String encoded = value.substring("=?base64?".length(), value.length() - "?=".length());
			return new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
		}
		return value;
	}

	// --- method dispatch --------------------------------------------------------------

	private ObjectNode dispatch(String method, JsonNode params) {
		return switch (method) {
			case "server/discover" -> cacheable(discover());
			case "tools/list" -> cacheable(Map.of("tools", catalog.tools().stream().map(Features.ToolFeature::descriptor).toList()));
			case "tools/call" -> plain(toolsCall(params));
			case "resources/list" -> cacheable(
					Map.of("resources", catalog.resources().stream().map(Features.ResourceFeature::descriptor).toList()));
			case "resources/templates/list" -> cacheable(Map.of("resourceTemplates",
					catalog.resourceTemplates().stream().map(Features.ResourceTemplateFeature::descriptor).toList()));
			case "resources/read" -> cacheable(resourcesRead(params));
			case "prompts/list" -> cacheable(
					Map.of("prompts", catalog.prompts().stream().map(Features.PromptFeature::descriptor).toList()));
			case "prompts/get" -> plain(promptsGet(params));
			case "completion/complete" -> plain(completionComplete(params));
			default -> throw McpError.methodNotFound(method);
		};
	}

	private DiscoverResult discover() {
		return new DiscoverResult(SUPPORTED_VERSIONS, catalog.capabilities(), ServerIdentity.instructions(config));
	}

	private CallToolResult toolsCall(JsonNode params) {
		String name = requiredText(params, "name");
		Features.ToolFeature tool = catalog.tools()
			.stream()
			.filter(candidate -> candidate.descriptor().name().equals(name))
			.findFirst()
			.orElseThrow(() -> McpError.invalidParams("Unknown tool: " + name));
		return tool.call(FeatureContext.local(), argumentsOf(params));
	}

	private ReadResourceResult resourcesRead(JsonNode params) {
		String uri = requiredText(params, "uri");
		for (Features.ResourceFeature resource : catalog.resources()) {
			if (resource.descriptor().uri().equals(uri)) {
				return readGuarded(() -> resource.read(FeatureContext.local(), uri));
			}
		}
		for (Features.ResourceTemplateFeature template : catalog.resourceTemplates()) {
			if (new UriTemplateMatcher(template.descriptor().uriTemplate()).matches(uri)) {
				return readGuarded(() -> template.read(FeatureContext.local(), uri));
			}
		}
		throw McpError.invalidParams("Unknown resource: " + uri);
	}

	private ReadResourceResult readGuarded(java.util.function.Supplier<ReadResourceResult> read) {
		try {
			return read.get();
		}
		catch (WorkspaceException e) {
			throw McpError.invalidParams(e.getMessage());
		}
	}

	private GetPromptResult promptsGet(JsonNode params) {
		String name = requiredText(params, "name");
		Features.PromptFeature prompt = catalog.prompts()
			.stream()
			.filter(candidate -> candidate.descriptor().name().equals(name))
			.findFirst()
			.orElseThrow(() -> McpError.invalidParams("Unknown prompt: " + name));
		try {
			return prompt.get(FeatureContext.local(), argumentsOf(params));
		}
		catch (WorkspaceException e) {
			throw McpError.invalidParams(e.getMessage());
		}
	}

	private CompleteResult completionComplete(JsonNode params) {
		JsonNode ref = params.path("ref");
		String refType = ref.path("type").asText();
		String refUri = ref.path("uri").asText(null);
		String refName = ref.path("name").asText(null);

		Features.CompletionFeature completion = catalog.completions()
			.stream()
			.filter(candidate -> matchesRef(candidate.reference(), refType, refUri, refName))
			.findFirst()
			.orElseThrow(() -> McpError.invalidParams("Unknown completion reference"));

		String argumentName = requiredText(params.path("argument"), "name");
		String argumentValue = params.path("argument").path("value").asText("");
		return completion.complete(FeatureContext.local(), argumentName, argumentValue);
	}

	private static boolean matchesRef(CompletionRef ref, String type, String uri, String name) {
		if (!ref.type().equals(type)) {
			return false;
		}
		return "ref/resource".equals(type) ? Objects.equals(ref.uri(), uri) : Objects.equals(ref.name(), name);
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> argumentsOf(JsonNode params) {
		JsonNode arguments = params.path("arguments");
		return arguments.isObject() ? json.convertValue(arguments, Map.class) : Map.of();
	}

	private static String requiredText(JsonNode params, String field) {
		JsonNode value = params.path(field);
		if (!value.isTextual() || value.asText().isBlank()) {
			throw McpError.invalidParams("Missing required parameter '" + field + "'");
		}
		return value.asText();
	}

	// --- response envelope --------------------------------------------------------------

	/** Wraps a result body for methods covered by {@code CacheableResult} (list/read/discover). */
	private ObjectNode cacheable(Object body) {
		ObjectNode node = envelope(body);
		node.put("ttlMs", 0);
		node.put("cacheScope", "private");
		return node;
	}

	/** Wraps a result body for methods that are not cacheable (call/get/complete). */
	private ObjectNode plain(Object body) {
		return envelope(body);
	}

	private ObjectNode envelope(Object body) {
		ObjectNode node = json.valueToTree(body);
		node.put("resultType", "complete");
		ObjectNode meta = node.putObject("_meta");
		meta.set(META_SERVER_INFO, json.valueToTree(serverInfo));
		return node;
	}

	private void writeSuccess(HttpServletResponse resp, JsonNode id, ObjectNode result) throws IOException {
		ObjectNode envelope = json.createObjectNode();
		envelope.put("jsonrpc", "2.0");
		envelope.set("id", id);
		envelope.set("result", result);
		resp.setStatus(HttpServletResponse.SC_OK);
		writeJson(resp, envelope);
	}

	private void writeError(HttpServletResponse resp, JsonNode id, McpError error) throws IOException {
		ObjectNode envelope = json.createObjectNode();
		envelope.put("jsonrpc", "2.0");
		envelope.set("id", id);
		ObjectNode errorNode = envelope.putObject("error");
		errorNode.put("code", error.rpcCode);
		errorNode.put("message", error.getMessage());
		if (error.data != null) {
			errorNode.set("data", json.valueToTree(error.data));
		}
		resp.setStatus(error.httpStatus);
		writeJson(resp, envelope);
	}

	private void writeJson(HttpServletResponse resp, ObjectNode body) throws IOException {
		resp.setContentType("application/json;charset=UTF-8");
		json.writeValue(resp.getOutputStream(), body);
	}

}
