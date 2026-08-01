package dev.mcp.workspace;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.mcp.workspace.completion.PathCompletions;
import dev.mcp.workspace.config.ServerConfig;
import dev.mcp.workspace.core.FeatureCatalog;
import dev.mcp.workspace.fs.WorkspaceService;
import dev.mcp.workspace.prompts.WorkspacePrompts;
import dev.mcp.workspace.resources.WorkspaceResources;
import dev.mcp.workspace.tools.WorkspaceTools;
import dev.mcp.workspace.transport.HttpRunner;

/**
 * Entry point: parse configuration, build the feature catalog once, then hand it to the
 * transport the operator asked for.
 */
public final class Main {

	public static void main(String[] args) throws Exception {
		ServerConfig config;
		try {
			config = ServerConfig.parse(args);
		}
		catch (ServerConfig.HelpRequested e) {
			System.err.print(ServerConfig.usage());
			return;
		}
		catch (IllegalArgumentException e) {
			System.err.println(e.getMessage());
			System.err.println();
			System.err.print(ServerConfig.usage());
			System.exit(2);
			return;
		}

		// Optional fields (title, description, structuredContent, ...) are absent from
		// most descriptors; omitting rather than nulling them keeps the wire format
		// aligned with the specification's own examples.
		ObjectMapper json = new ObjectMapper().setSerializationInclusion(JsonInclude.Include.NON_NULL);
		WorkspaceService workspace = new WorkspaceService(config);
		FeatureCatalog catalog = buildCatalog(workspace, json);

		HttpRunner.run(config, catalog, json);
	}

	static FeatureCatalog buildCatalog(WorkspaceService workspace, ObjectMapper json) {
		return new FeatureCatalog(WorkspaceTools.all(workspace, json), WorkspaceResources.resources(workspace, json),
				WorkspaceResources.templates(workspace), WorkspacePrompts.all(workspace),
				PathCompletions.all(workspace));
	}

	private Main() {
	}

}
