package dev.mcp.workspace.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.mcp.workspace.core.FeatureContext;
import dev.mcp.workspace.fs.WorkspaceService;
import dev.mcp.workspace.protocol.CallToolResult;
import dev.mcp.workspace.protocol.Tool;
import dev.mcp.workspace.protocol.ToolAnnotations;

/**
 * The only mutating tool. It is registered only when the server was started with
 * {@code --allow-write}, so a read-only deployment does not merely refuse the call — it
 * never advertises the capability at all.
 */
final class WriteFileTool extends AbstractWorkspaceTool {

	private static final String INPUT_SCHEMA = """
			{
			  "type": "object",
			  "properties": {
			    "path": {
			      "type": "string",
			      "description": "File to write, relative to the workspace root."
			    },
			    "content": {
			      "type": "string",
			      "description": "Full UTF-8 contents to write. The file is replaced, not appended to."
			    },
			    "overwrite": {
			      "type": "boolean",
			      "description": "Allow replacing an existing file.",
			      "default": false
			    },
			    "createDirectories": {
			      "type": "boolean",
			      "description": "Create missing parent directories.",
			      "default": false
			    }
			  },
			  "required": ["path", "content"],
			  "additionalProperties": false
			}
			""";

	private static final String OUTPUT_SCHEMA = """
			{
			  "type": "object",
			  "properties": {
			    "path": { "type": "string" },
			    "bytesWritten": { "type": "integer" },
			    "created": { "type": "boolean" }
			  },
			  "required": ["path", "bytesWritten", "created"]
			}
			""";

	private final Tool descriptor;

	WriteFileTool(WorkspaceService workspace, ObjectMapper json) {
		super(workspace, json);
		this.descriptor = new Tool("write_file", "Write file",
				"Write UTF-8 text to a file in the workspace, replacing its entire contents. Requires the "
						+ "server to have been started with writes enabled.",
				Schemas.parse(json, INPUT_SCHEMA), Schemas.parse(json, OUTPUT_SCHEMA),
				new ToolAnnotations("Write file", false, true, true, false));
	}

	@Override
	public Tool descriptor() {
		return descriptor;
	}

	@Override
	protected CallToolResult execute(FeatureContext ctx, Args args) {
		WorkspaceService.WriteResult result = workspace.write(args.requiredString("path"),
				args.requiredString("content"), args.bool("createDirectories", false), args.bool("overwrite", false));
		ctx.info((result.created() ? "created " : "updated ") + result.path());
		String text = "%s %s (%d bytes)".formatted(result.created() ? "Created" : "Updated", result.path(),
				result.bytesWritten());
		return Results.of(json, text, result);
	}

}
