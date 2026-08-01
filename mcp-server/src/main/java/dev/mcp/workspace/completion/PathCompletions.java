package dev.mcp.workspace.completion;

import java.util.List;
import java.util.Locale;

import dev.mcp.workspace.core.FeatureContext;
import dev.mcp.workspace.core.Features;
import dev.mcp.workspace.fs.WorkspaceService;
import dev.mcp.workspace.prompts.WorkspacePrompts;
import dev.mcp.workspace.protocol.CompleteResult;
import dev.mcp.workspace.protocol.CompletionRef;
import dev.mcp.workspace.protocol.CompletionValues;
import dev.mcp.workspace.resources.WorkspaceResources;

/**
 * Argument autocompletion for anything that takes a workspace path.
 *
 * <p>
 * The completion result is capped at the 100 values the specification allows, with
 * {@code total} and {@code hasMore} reporting what was left out so a client can tell the
 * difference between "no more matches" and "more exist".
 */
public final class PathCompletions {

	/** Per the specification, a completion response must not exceed 100 values. */
	private static final int MAX_VALUES = 100;

	/** Upper bound on the workspace scan backing a single completion request. */
	private static final int SCAN_LIMIT = 5000;

	private PathCompletions() {
	}

	public static List<Features.CompletionFeature> all(WorkspaceService workspace) {
		return List.of(
				new PathCompletion(CompletionRef.resource(WorkspaceResources.FILE_URI_TEMPLATE), workspace, "path"),
				new PathCompletion(CompletionRef.prompt(WorkspacePrompts.SUMMARIZE_FILE), workspace, "path"),
				new PathCompletion(CompletionRef.prompt(WorkspacePrompts.EXPLAIN_CODE), workspace, "path"));
	}

	private record PathCompletion(CompletionRef reference, WorkspaceService workspace, String argumentName)
			implements Features.CompletionFeature {

		@Override
		public CompleteResult complete(FeatureContext ctx, String argumentName, String argumentValue) {
			if (!this.argumentName.equals(argumentName)) {
				return empty();
			}

			String prefix = argumentValue.toLowerCase(Locale.ROOT);
			List<String> matches = workspace.allPaths(SCAN_LIMIT)
				.stream()
				.filter(path -> path.toLowerCase(Locale.ROOT).startsWith(prefix))
				.toList();

			List<String> values = matches.size() > MAX_VALUES ? matches.subList(0, MAX_VALUES) : matches;
			return new CompleteResult(new CompletionValues(values, matches.size(), matches.size() > values.size()));
		}

		private static CompleteResult empty() {
			return new CompleteResult(new CompletionValues(List.of(), 0, false));
		}
	}

}
