package dev.mcp.workspace.core;

import java.util.Map;

import dev.mcp.workspace.protocol.CallToolResult;
import dev.mcp.workspace.protocol.CompleteResult;
import dev.mcp.workspace.protocol.CompletionRef;
import dev.mcp.workspace.protocol.GetPromptResult;
import dev.mcp.workspace.protocol.Prompt;
import dev.mcp.workspace.protocol.ReadResourceResult;
import dev.mcp.workspace.protocol.Resource;
import dev.mcp.workspace.protocol.ResourceTemplate;
import dev.mcp.workspace.protocol.Tool;

/**
 * Transport-agnostic contracts for the four server-side MCP feature kinds.
 *
 * <p>
 * Parameters are plain Java types (strings, maps) rather than JSON-RPC request wrappers,
 * so the workspace logic depends on nothing about how a request arrived.
 * {@code dev.mcp.workspace.transport.McpDispatcher} is the only class that knows how these
 * feature kinds map onto JSON-RPC methods and the 2026-07-28 wire envelope.
 */
public final class Features {

	private Features() {
	}

	/** A callable tool: a descriptor plus its implementation. */
	public interface ToolFeature {

		Tool descriptor();

		CallToolResult call(FeatureContext ctx, Map<String, Object> arguments);

	}

	/** A fixed-URI resource. */
	public interface ResourceFeature {

		Resource descriptor();

		ReadResourceResult read(FeatureContext ctx, String uri);

	}

	/** An RFC 6570 templated resource family. */
	public interface ResourceTemplateFeature {

		ResourceTemplate descriptor();

		ReadResourceResult read(FeatureContext ctx, String uri);

	}

	/** A prompt template. */
	public interface PromptFeature {

		Prompt descriptor();

		GetPromptResult get(FeatureContext ctx, Map<String, Object> arguments);

	}

	/** Argument autocompletion for one prompt or resource template. */
	public interface CompletionFeature {

		CompletionRef reference();

		CompleteResult complete(FeatureContext ctx, String argumentName, String argumentValue);

	}

}
