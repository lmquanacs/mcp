package dev.mcp.workspace.transport;

import java.util.List;
import java.util.Map;

/**
 * A JSON-RPC error paired with the HTTP status the 2026-07-28 transport binding requires
 * for it. Thrown during request validation or dispatch and caught once, centrally, by
 * {@link McpServlet}.
 */
final class McpError extends RuntimeException {

	static final int PARSE_ERROR = -32700;

	static final int INVALID_REQUEST = -32600;

	static final int METHOD_NOT_FOUND = -32601;

	static final int INVALID_PARAMS = -32602;

	static final int INTERNAL_ERROR = -32603;

	static final int HEADER_MISMATCH = -32020;

	static final int UNSUPPORTED_PROTOCOL_VERSION = -32022;

	final int httpStatus;

	final int rpcCode;

	final transient Object data;

	McpError(int httpStatus, int rpcCode, String message, Object data) {
		super(message);
		this.httpStatus = httpStatus;
		this.rpcCode = rpcCode;
		this.data = data;
	}

	static McpError parseError(String message) {
		return new McpError(400, PARSE_ERROR, message, null);
	}

	static McpError invalidRequest(String message) {
		return new McpError(400, INVALID_REQUEST, message, null);
	}

	static McpError methodNotFound(String method) {
		return new McpError(404, METHOD_NOT_FOUND, "Method not found: " + method, null);
	}

	static McpError invalidParams(String message) {
		return new McpError(400, INVALID_PARAMS, message, null);
	}

	static McpError internalError(String message) {
		return new McpError(500, INTERNAL_ERROR, message, null);
	}

	static McpError headerMismatch(String message) {
		return new McpError(400, HEADER_MISMATCH, message, null);
	}

	static McpError unsupportedProtocolVersion(String requested, List<String> supported) {
		return new McpError(400, UNSUPPORTED_PROTOCOL_VERSION, "Unsupported protocol version",
				Map.of("supported", supported, "requested", requested));
	}

}
