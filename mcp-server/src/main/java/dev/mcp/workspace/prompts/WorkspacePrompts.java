package dev.mcp.workspace.prompts;

import java.util.List;
import java.util.Map;

import dev.mcp.workspace.core.FeatureContext;
import dev.mcp.workspace.core.Features;
import dev.mcp.workspace.fs.WorkspaceException;
import dev.mcp.workspace.fs.WorkspaceService;
import dev.mcp.workspace.protocol.GetPromptResult;
import dev.mcp.workspace.protocol.Prompt;
import dev.mcp.workspace.protocol.PromptArgument;
import dev.mcp.workspace.protocol.PromptMessage;
import dev.mcp.workspace.protocol.TextContent;

/**
 * Prompts are user-initiated: a client surfaces them as slash commands or menu entries,
 * so each one resolves its own file content server-side and hands back a ready-to-send
 * message rather than expecting the model to fetch anything first.
 */
public final class WorkspacePrompts {

	public static final String SUMMARIZE_FILE = "summarize_file";

	public static final String EXPLAIN_CODE = "explain_code";

	private WorkspacePrompts() {
	}

	public static List<Features.PromptFeature> all(WorkspaceService workspace) {
		return List.of(new SummarizeFilePrompt(workspace), new ExplainCodePrompt(workspace));
	}

	private record SummarizeFilePrompt(WorkspaceService workspace) implements Features.PromptFeature {

		@Override
		public Prompt descriptor() {
			return new Prompt(SUMMARIZE_FILE, "Summarize a file", "Summarise a workspace file for a chosen audience.",
					List.of(new PromptArgument("path", null, "File to summarise, relative to the workspace root", true),
							new PromptArgument("audience", null,
									"Who the summary is for, e.g. 'a new teammate' or 'a reviewer'", false)));
		}

		@Override
		public GetPromptResult get(FeatureContext ctx, Map<String, Object> arguments) {
			Map<String, Object> args = arguments == null ? Map.of() : arguments;
			String path = required(args, "path");
			String audience = args.getOrDefault("audience", "a developer new to this codebase").toString();
			WorkspaceService.FileSlice slice = workspace.read(path, 1, 0);

			String text = """
					Summarise the following file for %s.

					Cover what it is responsible for, the key types or functions it defines, and anything \
					surprising a reader should know. Keep it under 200 words.

					File: %s (%d lines)

					```
					%s```
					""".formatted(audience, slice.path(), slice.totalLines(), slice.content());

			return new GetPromptResult("Summary request for " + slice.path(),
					List.of(new PromptMessage("user", TextContent.of(text))));
		}
	}

	private record ExplainCodePrompt(WorkspaceService workspace) implements Features.PromptFeature {

		@Override
		public Prompt descriptor() {
			return new Prompt(EXPLAIN_CODE, "Explain code",
					"Walk through a file, or a line range within it, with a specific focus.",
					List.of(
							new PromptArgument("path", null, "File to explain, relative to the workspace root", true),
							new PromptArgument("focus", null,
									"What to concentrate on, e.g. 'error handling' or 'concurrency'", false),
							new PromptArgument("startLine", null, "First line to explain", false),
							new PromptArgument("endLine", null, "Last line to explain", false)));
		}

		@Override
		public GetPromptResult get(FeatureContext ctx, Map<String, Object> arguments) {
			Map<String, Object> args = arguments == null ? Map.of() : arguments;
			String path = required(args, "path");
			String focus = args.getOrDefault("focus", "the overall control flow").toString();
			int startLine = intArg(args, "startLine", 1);
			int endLine = intArg(args, "endLine", 0);
			WorkspaceService.FileSlice slice = workspace.read(path, startLine, endLine);

			String text = """
					Explain the code below, concentrating on %s.

					Describe what it does step by step, call out any assumptions it makes, and flag anything \
					that looks like a latent bug. Do not restate the code line by line.

					File: %s (lines %d-%d of %d)

					```
					%s```
					""".formatted(focus, slice.path(), slice.startLine(), slice.endLine(), slice.totalLines(),
					slice.content());

			return new GetPromptResult("Explanation request for " + slice.path(),
					List.of(new PromptMessage("user", TextContent.of(text))));
		}
	}

	private static String required(Map<String, Object> args, String name) {
		Object value = args.get(name);
		if (value == null || String.valueOf(value).isBlank()) {
			throw new WorkspaceException("Missing required prompt argument '" + name + "'");
		}
		return String.valueOf(value);
	}

	private static int intArg(Map<String, Object> args, String name, int fallback) {
		Object value = args.get(name);
		if (value instanceof Number n) {
			return n.intValue();
		}
		if (value == null || String.valueOf(value).isBlank()) {
			return fallback;
		}
		try {
			return Integer.parseInt(String.valueOf(value).trim());
		}
		catch (NumberFormatException e) {
			throw new WorkspaceException("Prompt argument '" + name + "' must be an integer, got: " + value);
		}
	}

}
