package dev.mcp.client.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CompletionValues(List<String> values, Integer total, Boolean hasMore) {
}
