package dev.mcp.workspace.protocol;

import java.util.Map;

public record Tool(String name, String title, String description, Map<String, Object> inputSchema,
		Map<String, Object> outputSchema, ToolAnnotations annotations) {
}
