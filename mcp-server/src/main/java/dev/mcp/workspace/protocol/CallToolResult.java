package dev.mcp.workspace.protocol;

import java.util.List;
import java.util.Map;

public record CallToolResult(List<TextContent> content, Map<String, Object> structuredContent, boolean isError) {
}
