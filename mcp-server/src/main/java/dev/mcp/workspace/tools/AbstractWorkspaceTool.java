package dev.mcp.workspace.tools;

import java.io.UncheckedIOException;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.mcp.workspace.core.FeatureContext;
import dev.mcp.workspace.core.Features;
import dev.mcp.workspace.fs.WorkspaceException;
import dev.mcp.workspace.fs.WorkspaceService;
import dev.mcp.workspace.protocol.CallToolResult;

/**
 * Shared plumbing for workspace tools: argument wrapping and the error contract.
 *
 * <p>
 * Expected failures — a missing file, a path outside the sandbox, a file over the read
 * limit — are returned as {@code isError: true} results rather than thrown, so the model
 * receives the reason and can correct its next call. Unexpected failures are also
 * converted, because letting them escape would surface as an opaque protocol error.
 */
abstract class AbstractWorkspaceTool implements Features.ToolFeature {

	protected final WorkspaceService workspace;

	protected final ObjectMapper json;

	protected AbstractWorkspaceTool(WorkspaceService workspace, ObjectMapper json) {
		this.workspace = workspace;
		this.json = json;
	}

	@Override
	public final CallToolResult call(FeatureContext ctx, Map<String, Object> arguments) {
		try {
			return execute(ctx, Args.of(arguments));
		}
		catch (WorkspaceException e) {
			return Results.error(e.getMessage());
		}
		catch (UncheckedIOException e) {
			ctx.warn(descriptor().name() + " failed: " + e.getMessage());
			return Results.error("I/O error: " + e.getMessage());
		}
		catch (RuntimeException e) {
			ctx.warn(descriptor().name() + " failed unexpectedly: " + e);
			return Results.error(descriptor().name() + " failed: " + e.getClass().getSimpleName() + ": "
					+ e.getMessage());
		}
	}

	protected abstract CallToolResult execute(FeatureContext ctx, Args args);

}
