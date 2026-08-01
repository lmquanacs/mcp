package dev.mcp.workspace.protocol;

public record ToolAnnotations(String title, boolean readOnlyHint, boolean destructiveHint, boolean idempotentHint,
		boolean openWorldHint) {
}
