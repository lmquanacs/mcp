package dev.mcp.workspace.tools;

import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.mcp.workspace.core.FeatureContext;
import dev.mcp.workspace.fs.WorkspaceService;
import dev.mcp.workspace.protocol.CallToolResult;
import dev.mcp.workspace.protocol.Tool;
import dev.mcp.workspace.protocol.ToolAnnotations;

final class ListDirectoryTool extends AbstractWorkspaceTool {

	private static final String INPUT_SCHEMA = """
			{
			  "type": "object",
			  "properties": {
			    "path": {
			      "type": "string",
			      "description": "Directory relative to the workspace root. Omit or use '.' for the root."
			    },
			    "recursive": {
			      "type": "boolean",
			      "description": "Walk subdirectories. Build output and VCS directories are always skipped.",
			      "default": false
			    }
			  },
			  "additionalProperties": false
			}
			""";

	private static final String OUTPUT_SCHEMA = """
			{
			  "type": "object",
			  "properties": {
			    "path": { "type": "string" },
			    "entries": {
			      "type": "array",
			      "items": {
			        "type": "object",
			        "properties": {
			          "path": { "type": "string" },
			          "type": { "type": "string", "enum": ["file", "directory", "symlink", "other"] },
			          "size": { "type": "integer" },
			          "modified": { "type": "string" }
			        },
			        "required": ["path", "type", "size", "modified"]
			      }
			    },
			    "truncated": { "type": "boolean" }
			  },
			  "required": ["path", "entries", "truncated"]
			}
			""";

	private final Tool descriptor;

	ListDirectoryTool(WorkspaceService workspace, ObjectMapper json) {
		super(workspace, json);
		this.descriptor = new Tool("list_directory", "List directory",
				"List the contents of a directory inside the workspace, with type, size and modification "
						+ "time for each entry.",
				Schemas.parse(json, INPUT_SCHEMA), Schemas.parse(json, OUTPUT_SCHEMA),
				new ToolAnnotations("List directory", true, false, true, false));
	}

	@Override
	public Tool descriptor() {
		return descriptor;
	}

	@Override
	protected CallToolResult execute(FeatureContext ctx, Args args) {
		WorkspaceService.Listing listing = workspace.list(args.string("path", "."), args.bool("recursive", false));

		String text = listing.entries().isEmpty() ? "(empty directory: " + listing.path() + ")"
				: listing.entries()
					.stream()
					.map(e -> "%-9s %10d  %s".formatted(e.type(), e.size(), e.path()))
					.collect(Collectors.joining("\n"));
		if (listing.truncated()) {
			text += "\n… truncated at " + workspace.config().maxDirectoryEntries() + " entries";
		}
		return Results.of(json, text, listing);
	}

}
