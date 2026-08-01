package dev.mcp.workspace.protocol;

import java.util.List;

public record Prompt(String name, String title, String description, List<PromptArgument> arguments) {
}
