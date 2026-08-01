package dev.mcp.workspace.tools;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.mcp.workspace.protocol.CallToolResult;
import dev.mcp.workspace.protocol.TextContent;

/**
 * Builds {@code tools/call} results that carry the same payload twice: a human/model
 * readable text block, and {@code structuredContent} matching the tool's declared output
 * schema. Clients that understand structured output get parseable data; the rest still
 * get usable text.
 */
final class Results {

	private Results() {
	}

	static CallToolResult of(ObjectMapper json, String text, Object structured) {
		return new CallToolResult(List.of(TextContent.of(text)), toMap(json, structured), false);
	}

	static CallToolResult text(String text) {
		return new CallToolResult(List.of(TextContent.of(text)), null, false);
	}

	/** Tool-level failure: reported in-band so the model can see and recover from it. */
	static CallToolResult error(String message) {
		return new CallToolResult(List.of(TextContent.of(message)), null, true);
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> toMap(ObjectMapper json, Object value) {
		return json.convertValue(value, Map.class);
	}

}
