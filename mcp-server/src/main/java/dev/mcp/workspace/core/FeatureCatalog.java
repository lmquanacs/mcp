package dev.mcp.workspace.core;

import java.util.List;
import java.util.Map;

import dev.mcp.workspace.protocol.ServerCapabilities;

/**
 * Everything this server exposes, independent of transport.
 *
 * <p>
 * {@link #capabilities()} is derived from the catalog contents rather than hand-declared,
 * so a capability can never be advertised without a handler behind it.
 */
public record FeatureCatalog(List<Features.ToolFeature> tools, List<Features.ResourceFeature> resources,
		List<Features.ResourceTemplateFeature> resourceTemplates, List<Features.PromptFeature> prompts,
		List<Features.CompletionFeature> completions) {

	public FeatureCatalog {
		tools = List.copyOf(tools);
		resources = List.copyOf(resources);
		resourceTemplates = List.copyOf(resourceTemplates);
		prompts = List.copyOf(prompts);
		completions = List.copyOf(completions);
	}

	public ServerCapabilities capabilities() {
		return new ServerCapabilities(tools.isEmpty() ? null : Map.of(),
				(resources.isEmpty() && resourceTemplates.isEmpty()) ? null : Map.of(),
				prompts.isEmpty() ? null : Map.of(), completions.isEmpty() ? null : Map.of());
	}
}
