package dev.mcp.workspace.protocol;

/** This server only ever serves UTF-8 text resources, never base64 {@code blob} contents. */
public record ResourceContents(String uri, String mimeType, String text) {
}
