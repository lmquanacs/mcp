package dev.mcp.workspace.tools;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.mcp.workspace.core.Features;
import dev.mcp.workspace.fs.WorkspaceService;

/** Assembles the tool set, which depends on whether writes are enabled. */
public final class WorkspaceTools {

	private WorkspaceTools() {
	}

	public static List<Features.ToolFeature> all(WorkspaceService workspace, ObjectMapper json) {
		List<Features.ToolFeature> tools = new ArrayList<>(List.of(new ListDirectoryTool(workspace, json),
				new ReadFileTool(workspace, json), new SearchTextTool(workspace, json),
				new FileInfoTool(workspace, json)));
		if (workspace.config().allowWrite()) {
			tools.add(new WriteFileTool(workspace, json));
		}
		return List.copyOf(tools);
	}

}
