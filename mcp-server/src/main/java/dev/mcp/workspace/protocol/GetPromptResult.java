package dev.mcp.workspace.protocol;

import java.util.List;

public record GetPromptResult(String description, List<PromptMessage> messages) {
}
