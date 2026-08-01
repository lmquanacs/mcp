package dev.mcp.client.model;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record Tool(String name, String title, String description, Map<String, Object> inputSchema,
		Map<String, Object> outputSchema, Map<String, Object> annotations) {
}
