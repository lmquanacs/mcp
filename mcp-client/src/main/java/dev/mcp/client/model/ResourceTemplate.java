package dev.mcp.client.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ResourceTemplate(String uriTemplate, String name, String title, String description, String mimeType) {
}
