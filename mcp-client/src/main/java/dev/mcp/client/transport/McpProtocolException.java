package dev.mcp.client.transport;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * A JSON-RPC error object returned by the server, as opposed to a transport-level failure
 * (connection refused, non-2xx status, malformed body).
 */
public final class McpProtocolException extends RuntimeException {

	private final int code;

	private final transient JsonNode data;

	public McpProtocolException(int code, String message, JsonNode data) {
		super(message);
		this.code = code;
		this.data = data;
	}

	public int code() {
		return code;
	}

	public JsonNode data() {
		return data;
	}

}
