package dev.mcp.workspace.protocol;

import java.util.List;

/** The result of {@code server/discover}: supported versions, capabilities, and identity. */
public record DiscoverResult(List<String> supportedVersions, ServerCapabilities capabilities, String instructions) {
}
