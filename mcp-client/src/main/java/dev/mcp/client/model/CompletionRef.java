package dev.mcp.client.model;

import com.fasterxml.jackson.annotation.JsonInclude;

/** What {@code completion/complete} is completing an argument against: a resource template or a prompt. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CompletionRef(String type, String uri, String name) {

	public static CompletionRef resource(String uriTemplate) {
		return new CompletionRef("ref/resource", uriTemplate, null);
	}

	public static CompletionRef prompt(String promptName) {
		return new CompletionRef("ref/prompt", null, promptName);
	}

}
