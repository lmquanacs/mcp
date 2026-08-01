package dev.mcp.client.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** One entry of a {@code resources/read} result: either {@code text} or base64 {@code blob}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ResourceContents(String uri, String mimeType, String text, String blob) {
}
