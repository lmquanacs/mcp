package dev.mcp.client.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record Prompt(String name, String title, String description, List<PromptArgument> arguments) {
}
