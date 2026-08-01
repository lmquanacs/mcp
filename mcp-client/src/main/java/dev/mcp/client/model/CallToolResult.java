package dev.mcp.client.model;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CallToolResult(List<ContentBlock> content, Map<String, Object> structuredContent, boolean isError) {
}
