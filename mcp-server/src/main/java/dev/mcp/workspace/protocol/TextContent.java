package dev.mcp.workspace.protocol;

/** This server only ever emits {@code text} content blocks. */
public record TextContent(String type, String text) {

	public static TextContent of(String text) {
		return new TextContent("text", text);
	}

}
