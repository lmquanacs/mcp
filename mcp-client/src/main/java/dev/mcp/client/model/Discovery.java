package dev.mcp.client.model;

import java.util.List;
import java.util.Map;

/**
 * The result of {@code server/discover}, plus the server identity carried in the
 * response's {@code _meta} rather than the result body itself.
 */
public record Discovery(List<String> supportedVersions, Map<String, Object> capabilities, String instructions,
		Implementation serverInfo) {
}
