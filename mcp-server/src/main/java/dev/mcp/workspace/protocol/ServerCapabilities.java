package dev.mcp.workspace.protocol;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * A present-but-empty map means "supported, no optional sub-features"; {@code null} means
 * the capability is absent entirely and is omitted from the serialised JSON. This server
 * never sets {@code listChanged} or {@code subscribe} — it has no persistent connection or
 * filesystem watcher to back either, so claiming them would be a lie no client could act on
 * safely.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ServerCapabilities(Map<String, Object> tools, Map<String, Object> resources,
		Map<String, Object> prompts, Map<String, Object> completions) {
}
