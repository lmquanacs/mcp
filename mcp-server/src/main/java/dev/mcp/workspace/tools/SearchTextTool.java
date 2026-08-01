package dev.mcp.workspace.tools;

import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.mcp.workspace.core.FeatureContext;
import dev.mcp.workspace.fs.WorkspaceService;
import dev.mcp.workspace.protocol.CallToolResult;
import dev.mcp.workspace.protocol.Tool;
import dev.mcp.workspace.protocol.ToolAnnotations;

final class SearchTextTool extends AbstractWorkspaceTool {

	private static final String INPUT_SCHEMA = """
			{
			  "type": "object",
			  "properties": {
			    "pattern": {
			      "type": "string",
			      "description": "Text to find. Treated literally unless regex is true."
			    },
			    "path": {
			      "type": "string",
			      "description": "Directory to search under, relative to the workspace root. Defaults to the root."
			    },
			    "regex": {
			      "type": "boolean",
			      "description": "Interpret pattern as a Java regular expression.",
			      "default": false
			    },
			    "glob": {
			      "type": "string",
			      "description": "Filename glob filter, for example '*.java'. Matches the file name only."
			    },
			    "caseSensitive": {
			      "type": "boolean",
			      "default": false
			    }
			  },
			  "required": ["pattern"],
			  "additionalProperties": false
			}
			""";

	private static final String OUTPUT_SCHEMA = """
			{
			  "type": "object",
			  "properties": {
			    "pattern": { "type": "string" },
			    "hits": {
			      "type": "array",
			      "items": {
			        "type": "object",
			        "properties": {
			          "path": { "type": "string" },
			          "line": { "type": "integer" },
			          "text": { "type": "string" }
			        },
			        "required": ["path", "line", "text"]
			      }
			    },
			    "filesScanned": { "type": "integer" },
			    "truncated": { "type": "boolean" }
			  },
			  "required": ["pattern", "hits", "filesScanned", "truncated"]
			}
			""";

	private final Tool descriptor;

	SearchTextTool(WorkspaceService workspace, ObjectMapper json) {
		super(workspace, json);
		this.descriptor = new Tool("search_text", "Search text",
				"Search workspace text files for a literal string or regular expression, returning "
						+ "file, line number and the matching line. Binary files and build directories are skipped.",
				Schemas.parse(json, INPUT_SCHEMA), Schemas.parse(json, OUTPUT_SCHEMA),
				new ToolAnnotations("Search text", true, false, true, false));
	}

	@Override
	public Tool descriptor() {
		return descriptor;
	}

	@Override
	protected CallToolResult execute(FeatureContext ctx, Args args) {
		WorkspaceService.SearchResult result = workspace.search(args.string("path", "."),
				args.requiredString("pattern"), args.bool("regex", false), args.string("glob", null),
				args.bool("caseSensitive", false));

		if (result.hits().isEmpty()) {
			return Results.of(json,
					"No matches for '" + result.pattern() + "' (" + result.filesScanned() + " files scanned)", result);
		}

		String text = result.hits()
			.stream()
			.map(hit -> hit.path() + ":" + hit.line() + ": " + hit.text())
			.collect(Collectors.joining("\n"));
		if (result.truncated()) {
			text += "\n… truncated at " + workspace.config().maxSearchResults() + " matches";
		}
		ctx.info("search_text matched " + result.hits().size() + " lines across " + result.filesScanned() + " files");
		return Results.of(json, text, result);
	}

}
