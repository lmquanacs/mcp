package dev.mcp.workspace.protocol;

import java.util.List;

public record ReadResourceResult(List<ResourceContents> contents) {
}
