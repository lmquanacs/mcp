package dev.mcp.workspace.transport;

import dev.mcp.workspace.config.ServerConfig;

/**
 * Server name, version and the {@code instructions} string sent during initialisation.
 *
 * <p>
 * Instructions are the server's chance to tell a model how to use it well. They describe
 * the sandbox and the addressing convention, which is what clients most often get wrong.
 */
public final class ServerIdentity {

	public static final String NAME = "workspace-mcp-server";

	public static final String VERSION = "0.1.0";

	/** The only protocol version this server negotiates; see {@code server/discover}. */
	public static final String PROTOCOL_VERSION = "2026-07-28";

	private ServerIdentity() {
	}

	public static String instructions(ServerConfig config) {
		return """
				Read-oriented access to a single sandboxed directory tree.

				Addressing: every path argument is relative to the workspace root (%s). Absolute paths and \
				paths escaping the root are refused. Use '.' for the root itself.

				Reading: prefer search_text to locate content and read_file with a line range to fetch it. \
				Files above %d bytes are refused rather than truncated silently. Build output, dependency \
				and VCS directories (.git, node_modules, build, dist, target) are skipped by listings and \
				searches.

				Writing: %s

				Resources: workspace://manifest describes this sandbox; workspace://files/{path} reads any \
				single file.
				""".formatted(config.root(), config.maxFileBytes(),
				config.allowWrite() ? "write_file replaces a file's entire contents. It requires overwrite=true "
						+ "to replace an existing file." : "disabled on this server; no tool can modify the workspace.");
	}

}
