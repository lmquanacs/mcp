package dev.mcp.client.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GetPromptResult(String description, List<PromptMessage> messages) {
}
