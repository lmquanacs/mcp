package dev.mcp.workspace.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.mcp.workspace.core.FeatureContext;
import dev.mcp.workspace.fs.WorkspaceService;
import dev.mcp.workspace.protocol.CallToolResult;
import dev.mcp.workspace.protocol.Tool;
import dev.mcp.workspace.protocol.ToolAnnotations;

final class FileInfoTool extends AbstractWorkspaceTool {

	private static final String INPUT_SCHEMA = """
			{
			  "type": "object",
			  "properties": {
			    "path": {
			      "type": "string",
			      "description": "File or directory to describe, relative to the workspace root."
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
			    "type": { "type": "string", "enum": ["file", "directory", "symlink", "other"] },
			    "size": { "type": "integer" },
			    "modified": { "type": "string" },
			    "readable": { "type": "boolean" },
			    "writable": { "type": "boolean" }
			  },
			  "required": ["path", "type", "size", "modified", "readable", "writable"]
			}
			""";

	private final Tool descriptor;

	FileInfoTool(WorkspaceService workspace, ObjectMapper json) {
		super(workspace, json);
		this.descriptor = new Tool("file_info", "File info",
				"Describe a workspace path: kind, size in bytes, last modification time, and whether this "
						+ "server can read or write it.",
				Schemas.parse(json, INPUT_SCHEMA), Schemas.parse(json, OUTPUT_SCHEMA),
				new ToolAnnotations("File info", true, false, true, false));
	}

	@Override
	public Tool descriptor() {
		return descriptor;
	}

	@Override
	protected CallToolResult execute(FeatureContext ctx, Args args) {
		WorkspaceService.Info info = workspace.info(args.requiredString("path"));
		String text = "%s  type=%s  size=%d  modified=%s  readable=%s  writable=%s".formatted(info.path(), info.type(),
				info.size(), info.modified(), info.readable(), info.writable());
		return Results.of(json, text, info);
	}

}
