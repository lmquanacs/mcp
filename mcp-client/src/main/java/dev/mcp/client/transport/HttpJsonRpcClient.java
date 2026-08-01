package dev.mcp.client.transport;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.mcp.client.model.Implementation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A minimal JSON-RPC 2.0 transport over the JDK's own {@link HttpClient}, speaking MCP
 * {@value #PROTOCOL_VERSION}'s Streamable HTTP binding: every call is a single POST that
 * mirrors its protocol version, capabilities and (for named operations) target name into
 * HTTP headers, and answers with either a plain JSON body or a {@code text/event-stream}
 * carrying one {@code data:} event.
 *
 * <p>
 * This is deliberately not built on the MCP Java SDK's client — the SDK does not yet
 * implement this protocol revision (there is no {@code initialize} handshake, no session,
 * and every request carries its own metadata), so this class talks the wire format directly
 * with nothing but {@code java.net.http} and Jackson.
 */
public final class HttpJsonRpcClient {

	private static final Logger LOG = LoggerFactory.getLogger(HttpJsonRpcClient.class);

	public static final String PROTOCOL_VERSION = "2026-07-28";

	private static final String META_PROTOCOL_VERSION = "io.modelcontextprotocol/protocolVersion";

	private static final String META_CLIENT_CAPABILITIES = "io.modelcontextprotocol/clientCapabilities";

	private static final String META_CLIENT_INFO = "io.modelcontextprotocol/clientInfo";

	private final HttpClient httpClient;

	private final URI endpoint;

	private final ObjectMapper mapper;

	private final Implementation clientInfo;

	private final AtomicLong nextId = new AtomicLong(1);

	public HttpJsonRpcClient(HttpClient httpClient, URI endpoint, ObjectMapper mapper, Implementation clientInfo) {
		this.httpClient = httpClient;
		this.endpoint = endpoint;
		this.mapper = mapper;
		this.clientInfo = clientInfo;
	}

	/**
	 * Sends a request and returns its {@code result} node, or throws on a JSON-RPC error.
	 * {@code mcpName} is mirrored into the {@code Mcp-Name} header when the method requires
	 * one ({@code tools/call}, {@code resources/read}, {@code prompts/get}); pass
	 * {@code null} otherwise.
	 */
	public JsonNode call(String method, Map<String, Object> params, String mcpName)
			throws IOException, InterruptedException {
		long id = nextId.getAndIncrement();
		ObjectNode paramsNode = (ObjectNode) mapper.valueToTree(params == null ? Map.of() : params);
		ObjectNode meta = paramsNode.putObject("_meta");
		meta.put(META_PROTOCOL_VERSION, PROTOCOL_VERSION);
		meta.putObject(META_CLIENT_CAPABILITIES);
		if (clientInfo != null) {
			meta.set(META_CLIENT_INFO, mapper.valueToTree(clientInfo));
		}

		ObjectNode request = mapper.createObjectNode();
		request.put("jsonrpc", "2.0");
		request.put("id", id);
		request.put("method", method);
		request.set("params", paramsNode);

		JsonNode response = parseBody(send(request, method, mcpName));
		if (response.has("error")) {
			JsonNode error = response.get("error");
			throw new McpProtocolException(error.path("code").asInt(), error.path("message").asText(),
					error.get("data"));
		}
		return response.path("result");
	}

	private HttpResponse<String> send(ObjectNode request, String method, String mcpName)
			throws IOException, InterruptedException {
		String body = mapper.writeValueAsString(request);
		HttpRequest.Builder builder = HttpRequest.newBuilder(endpoint)
			.header("Content-Type", "application/json")
			.header("Accept", "application/json, text/event-stream")
			.header("MCP-Protocol-Version", PROTOCOL_VERSION)
			.header("Mcp-Method", method)
			.POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
		if (mcpName != null) {
			builder.header("Mcp-Name", encodeHeaderValue(mcpName));
		}

		LOG.debug("--> {}", body);
		HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
		LOG.debug("<-- {} {}", response.statusCode(), response.body());
		// Deliberately not gated on status code: this server answers protocol-level
		// failures (unsupported version, header mismatch, unknown tool, ...) with a 4xx
		// status *and* a JSON-RPC error body, which callers should get as a
		// McpProtocolException, not a generic transport failure.
		return response;
	}

	private JsonNode parseBody(HttpResponse<String> response) throws IOException {
		String body = response.body();
		if (body == null || body.isBlank()) {
			throw new IOException("HTTP " + response.statusCode() + " with an empty body from " + endpoint);
		}
		String contentType = response.headers().firstValue("Content-Type").orElse("");
		return contentType.contains("text/event-stream") ? parseSse(body) : mapper.readTree(body);
	}

	/** Streamable HTTP may answer with SSE; take the last {@code data:} event as the response. */
	private JsonNode parseSse(String body) throws IOException {
		JsonNode last = null;
		for (String line : body.split("\\R")) {
			String trimmed = line.strip();
			if (trimmed.startsWith("data:")) {
				String data = trimmed.substring("data:".length()).strip();
				if (!data.isEmpty()) {
					last = mapper.readTree(data);
				}
			}
		}
		if (last == null) {
			throw new IOException("SSE response carried no data event: " + body);
		}
		return last;
	}

	/** Encodes a header value per the Streamable HTTP spec's Base64 sentinel format, if needed. */
	static String encodeHeaderValue(String value) {
		if (isPlainAsciiHeaderSafe(value) && !value.startsWith("=?base64?")) {
			return value;
		}
		String encoded = Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
		return "=?base64?" + encoded + "?=";
	}

	private static boolean isPlainAsciiHeaderSafe(String value) {
		if (value.isEmpty() || !value.equals(value.strip())) {
			return false;
		}
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			if (c < 0x20 || c > 0x7E) {
				return false;
			}
		}
		return true;
	}

}
