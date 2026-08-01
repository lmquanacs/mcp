package dev.mcp.workspace.config;

import java.nio.file.Path;

/**
 * Immutable runtime configuration, parsed from command line arguments with environment
 * variable fallbacks.
 *
 * <p>
 * Everything the server is allowed to touch is derived from {@link #root()}. Write access
 * is opt-in so the default deployment is read-only.
 */
public record ServerConfig(Path root, boolean allowWrite, String httpHost, int httpPort, String httpEndpoint,
		long maxFileBytes, int maxSearchResults, int maxDirectoryEntries) {

	public static final String DEFAULT_HTTP_ENDPOINT = "/mcp";

	public ServerConfig {
		if (root == null) {
			throw new IllegalArgumentException("root must not be null");
		}
		if (httpPort < 0 || httpPort > 65535) {
			throw new IllegalArgumentException("httpPort out of range: " + httpPort);
		}
		if (maxFileBytes <= 0) {
			throw new IllegalArgumentException("maxFileBytes must be positive");
		}
		root = root.toAbsolutePath().normalize();
	}

	/** Configuration for a read-only server on the defaults, used by tests and callers. */
	public static ServerConfig of(Path root, boolean allowWrite) {
		return new ServerConfig(root, allowWrite, "127.0.0.1", 3000, DEFAULT_HTTP_ENDPOINT, 1024L * 1024L, 200, 1000);
	}

	/**
	 * Parses CLI arguments. Recognised flags:
	 *
	 * <pre>
	 *   --root PATH                 (env MCP_WORKSPACE_ROOT, default cwd)
	 *   --allow-write               (env MCP_ALLOW_WRITE=true)
	 *   --host ADDR                 (env MCP_HTTP_HOST, default 127.0.0.1)
	 *   --port N                    (env MCP_HTTP_PORT, default 3000)
	 *   --endpoint PATH             (env MCP_HTTP_ENDPOINT, default /mcp)
	 *   --max-file-bytes N          (default 1048576)
	 *   --max-search-results N      (default 200)
	 *   --max-dir-entries N         (default 1000)
	 * </pre>
	 */
	public static ServerConfig parse(String[] args) {
		Path root = Path.of(envOr("MCP_WORKSPACE_ROOT", System.getProperty("user.dir")));
		boolean allowWrite = Boolean.parseBoolean(envOr("MCP_ALLOW_WRITE", "false"));
		String host = envOr("MCP_HTTP_HOST", "127.0.0.1");
		int port = Integer.parseInt(envOr("MCP_HTTP_PORT", "3000"));
		String endpoint = envOr("MCP_HTTP_ENDPOINT", DEFAULT_HTTP_ENDPOINT);
		long maxFileBytes = 1024L * 1024L;
		int maxSearchResults = 200;
		int maxDirEntries = 1000;

		for (int i = 0; i < args.length; i++) {
			String arg = args[i];
			switch (arg) {
				case "--root" -> root = Path.of(next(args, ++i, arg));
				case "--allow-write" -> allowWrite = true;
				case "--host" -> host = next(args, ++i, arg);
				case "--port" -> port = Integer.parseInt(next(args, ++i, arg));
				case "--endpoint" -> endpoint = next(args, ++i, arg);
				case "--max-file-bytes" -> maxFileBytes = Long.parseLong(next(args, ++i, arg));
				case "--max-search-results" -> maxSearchResults = Integer.parseInt(next(args, ++i, arg));
				case "--max-dir-entries" -> maxDirEntries = Integer.parseInt(next(args, ++i, arg));
				case "--help", "-h" -> throw new HelpRequested();
				default -> throw new IllegalArgumentException("Unknown argument: " + arg);
			}
		}

		if (!endpoint.startsWith("/")) {
			endpoint = "/" + endpoint;
		}
		return new ServerConfig(root, allowWrite, host, port, endpoint, maxFileBytes, maxSearchResults, maxDirEntries);
	}

	public static String usage() {
		return """
				Workspace MCP server (Streamable HTTP)

				Usage: workspace-mcp-server [options]

				  --root PATH               workspace sandbox root (default: current directory)
				  --allow-write             enable the write_file tool (default: off)
				  --host ADDR               bind address (default: 127.0.0.1)
				  --port N                  HTTP port (default: 3000)
				  --endpoint PATH           MCP endpoint path (default: /mcp)
				  --max-file-bytes N        largest file the server will read (default: 1048576)
				  --max-search-results N    cap on search_text hits (default: 200)
				  --max-dir-entries N       cap on list_directory entries (default: 1000)
				  -h, --help                print this help

				Every option also has an environment fallback: MCP_WORKSPACE_ROOT, MCP_ALLOW_WRITE,
				MCP_HTTP_HOST, MCP_HTTP_PORT, MCP_HTTP_ENDPOINT.

				The server binds to loopback by default. Binding to a routable address exposes the
				workspace to anything that can reach the port; put an authenticating proxy in front
				of it before doing so.
				""";
	}

	/** Thrown to unwind out of {@link #parse} when {@code --help} is present. */
	public static final class HelpRequested extends RuntimeException {

		public HelpRequested() {
			super("help requested", null, false, false);
		}

	}

	private static String next(String[] args, int index, String flag) {
		if (index >= args.length) {
			throw new IllegalArgumentException(flag + " requires a value");
		}
		return args[index];
	}

	private static String envOr(String key, String fallback) {
		String value = System.getenv(key);
		return (value == null || value.isBlank()) ? fallback : value;
	}
}
