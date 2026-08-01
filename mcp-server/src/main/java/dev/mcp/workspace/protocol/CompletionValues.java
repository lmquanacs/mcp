package dev.mcp.workspace.protocol;

import java.util.List;

public record CompletionValues(List<String> values, int total, boolean hasMore) {
}
