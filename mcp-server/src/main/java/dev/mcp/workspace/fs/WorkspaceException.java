package dev.mcp.workspace.fs;

/**
 * A failure that is the caller's fault and should be reported back as a tool error result
 * rather than a JSON-RPC protocol error.
 *
 * <p>
 * Per the MCP tool specification, errors inside tool execution belong in the result with
 * {@code isError: true} so the model can see and react to them; protocol-level errors are
 * reserved for malformed requests and unknown methods.
 */
public class WorkspaceException extends RuntimeException {

	public WorkspaceException(String message) {
		super(message);
	}

	public static WorkspaceException invalidPath(String path, String reason) {
		return new WorkspaceException("Invalid path '" + path + "': " + reason);
	}

	public static WorkspaceException outsideSandbox(String path) {
		return new WorkspaceException("Path '" + path + "' resolves outside the workspace root and was refused");
	}

	public static WorkspaceException notFound(String path) {
		return new WorkspaceException("No such file or directory: " + path);
	}

	public static WorkspaceException notAFile(String path) {
		return new WorkspaceException("Not a regular file: " + path);
	}

	public static WorkspaceException notADirectory(String path) {
		return new WorkspaceException("Not a directory: " + path);
	}

	public static WorkspaceException tooLarge(String path, long size, long limit) {
		return new WorkspaceException(
				"File '" + path + "' is " + size + " bytes, above the " + limit + " byte read limit");
	}

	public static WorkspaceException writesDisabled() {
		return new WorkspaceException("Writes are disabled. Restart the server with --allow-write to enable them.");
	}

}
