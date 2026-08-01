package dev.mcp.workspace.protocol;

/** What a {@code completion/complete} request is completing an argument against. */
public record CompletionRef(String type, String uri, String name) {

	public static CompletionRef resource(String uriTemplate) {
		return new CompletionRef("ref/resource", uriTemplate, null);
	}

	public static CompletionRef prompt(String promptName) {
		return new CompletionRef("ref/prompt", null, promptName);
	}

}
