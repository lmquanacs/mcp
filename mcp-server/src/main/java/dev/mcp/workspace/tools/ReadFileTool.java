package dev.mcp.workspace.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.mcp.workspace.core.FeatureContext;
import dev.mcp.workspace.fs.WorkspaceService;
import dev.mcp.workspace.protocol.CallToolResult;
import dev.mcp.workspace.protocol.Tool;
import dev.mcp.workspace.protocol.ToolAnnotations;

final class ReadFileTool extends AbstractWorkspaceTool {

	private static final String INPUT_SCHEMA = """
			{
			  "type": "object",
			  "properties": {
			    "path": {
			      "type": "string",
			      "description": "File to read, relative to the workspace root."
			    },
			    "startLine": {
			      "type": "integer",
			      "description": "First line to return, 1-based and inclusive.",
			      "minimum": 1,
			      "default": 1
			    },
			    "endLine": {
			      "type": "integer",
			      "description": "Last line to return, inclusive. Omit or use 0 to read to the end of the file."
			    }
			  },
			  "required": ["path"],
			  "additionalProperties": false
			}
			""";

	private static final String OUTPUT_SCHEMA = """
			{
			  "type": "object",
			  "properties": {
			    "path": { "type": "string" },
			    "content": { "type": "string" },
			    "startLine": { "type": "integer" },
			    "endLine": { "type": "integer" },
			    "totalLines": { "type": "integer" },
			    "truncated": { "type": "boolean" }
			  },
			  "required": ["path", "content", "startLine", "endLine", "totalLines", "truncated"]
			}
			""";

	private final Tool descriptor;

	ReadFileTool(WorkspaceService workspace, ObjectMapper json) {
		super(workspace, json);
		this.descriptor = new Tool("read_file", "Read file",
				"Read a UTF-8 text file from the workspace. Supports bounded line ranges so large files "
						+ "can be read in slices rather than all at once.",
				Schemas.parse(json, INPUT_SCHEMA), Schemas.parse(json, OUTPUT_SCHEMA),
				new ToolAnnotations("Read file", true, false, true, false));
	}

	@Override
	public Tool descriptor() {
		return descriptor;
	}

	@Override
	protected CallToolResult execute(FeatureContext ctx, Args args) {
		WorkspaceService.FileSlice slice = workspace.read(args.requiredString("path"), args.integer("startLine", 1),
				args.integer("endLine", 0));

		StringBuilder text = new StringBuilder();
		text.append("// ")
			.append(slice.path())
			.append(" (lines ")
			.append(slice.startLine())
			.append('-')
			.append(slice.endLine())
			.append(" of ")
			.append(slice.totalLines())
			.append(")\n")
			.append(slice.content());
		if (slice.truncated()) {
			text.append("\n… ").append(slice.totalLines() - slice.endLine()).append(" more lines not shown");
		}
		return Results.of(json, text.toString(), slice);
	}

}
