package dev.mcp.workspace.resources;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.mcp.workspace.core.FeatureContext;
import dev.mcp.workspace.core.Features;
import dev.mcp.workspace.fs.WorkspaceException;
import dev.mcp.workspace.fs.WorkspaceService;
import dev.mcp.workspace.protocol.ReadResourceResult;
import dev.mcp.workspace.protocol.Resource;
import dev.mcp.workspace.protocol.ResourceContents;
import dev.mcp.workspace.protocol.ResourceTemplate;

/**
 * Resources expose workspace content for a client to pull into context directly, without
 * a model deciding to call a tool.
 *
 * <p>
 * Two are published: a fixed {@code workspace://manifest} describing the sandbox and its
 * limits, and the template {@code workspace://files/{path}} for reading any single file.
 */
public final class WorkspaceResources {

	public static final String MANIFEST_URI = "workspace://manifest";

	public static final String FILE_URI_TEMPLATE = "workspace://files/{path}";

	private static final String FILE_URI_PREFIX = "workspace://files/";

	private WorkspaceResources() {
	}

	public static List<Features.ResourceFeature> resources(WorkspaceService workspace, ObjectMapper json) {
		return List.of(new ManifestResource(workspace, json));
	}

	public static List<Features.ResourceTemplateFeature> templates(WorkspaceService workspace) {
		return List.of(new FileResourceTemplate(workspace));
	}

	/** Decodes the {@code {path}} portion of a {@code workspace://files/...} URI. */
	static String pathFromUri(String uri) {
		if (uri == null || !uri.startsWith(FILE_URI_PREFIX)) {
			throw new WorkspaceException("Unsupported resource URI: " + uri);
		}
		String encoded = uri.substring(FILE_URI_PREFIX.length());
		return URLDecoder.decode(encoded, StandardCharsets.UTF_8);
	}

	/** Percent-encodes the characters that would otherwise break the URI, keeping '/' readable. */
	static String uriForPath(String relativePath) {
		String encoded = relativePath.replace("%", "%25")
			.replace(" ", "%20")
			.replace("#", "%23")
			.replace("?", "%3F");
		return FILE_URI_PREFIX + encoded;
	}

	private record ManifestResource(WorkspaceService workspace, ObjectMapper json)
			implements Features.ResourceFeature {

		@Override
		public Resource descriptor() {
			return new Resource(MANIFEST_URI, "workspace-manifest", "Workspace manifest",
					"Sandbox root, enforced limits, and whether writes are enabled for this server.",
					"application/json");
		}

		@Override
		public ReadResourceResult read(FeatureContext ctx, String uri) {
			Map<String, Object> manifest = new LinkedHashMap<>();
			manifest.put("root", workspace.config().root().toString());
			manifest.put("allowWrite", workspace.config().allowWrite());
			manifest.put("maxFileBytes", workspace.config().maxFileBytes());
			manifest.put("maxSearchResults", workspace.config().maxSearchResults());
			manifest.put("maxDirectoryEntries", workspace.config().maxDirectoryEntries());
			manifest.put("fileUriTemplate", FILE_URI_TEMPLATE);

			try {
				String body = json.writeValueAsString(manifest);
				return new ReadResourceResult(List.of(new ResourceContents(MANIFEST_URI, "application/json", body)));
			}
			catch (IOException e) {
				throw new UncheckedIOException("Failed to serialise workspace manifest", e);
			}
		}
	}

	private record FileResourceTemplate(WorkspaceService workspace) implements Features.ResourceTemplateFeature {

		@Override
		public ResourceTemplate descriptor() {
			return new ResourceTemplate(FILE_URI_TEMPLATE, "workspace-file", "Workspace file",
					"Any UTF-8 text file inside the workspace, addressed by its path relative to the root.",
					"text/plain");
		}

		@Override
		public ReadResourceResult read(FeatureContext ctx, String uri) {
			String path = pathFromUri(uri);
			WorkspaceService.FileSlice slice = workspace.read(path, 1, 0);
			return new ReadResourceResult(List.of(new ResourceContents(uri, "text/plain", slice.content())));
		}
	}

}
