package dev.mcp.workspace.protocol;

/** {@code role} is {@code "user"} or {@code "assistant"}; this server only ever sends {@code "user"}. */
public record PromptMessage(String role, TextContent content) {
}
