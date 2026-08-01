package dev.mcp.workspace.tools;

import java.util.Map;

import dev.mcp.workspace.fs.WorkspaceException;

/**
 * Typed accessors over the loosely-typed {@code arguments} map of a
 * {@code tools/call} request.
 *
 * <p>
 * The SDK validates arguments against each tool's declared input schema before the
 * handler runs, so these accessors handle shape coercion (JSON numbers arrive as
 * {@code Integer} or {@code Double} depending on the payload) rather than re-validating.
 */
final class Args {

	private final Map<String, Object> values;

	private Args(Map<String, Object> values) {
		this.values = values == null ? Map.of() : values;
	}

	static Args of(Map<String, Object> arguments) {
		return new Args(arguments);
	}

	String string(String name, String fallback) {
		Object value = values.get(name);
		return value == null ? fallback : String.valueOf(value);
	}

	String requiredString(String name) {
		Object value = values.get(name);
		if (value == null || String.valueOf(value).isBlank()) {
			throw new WorkspaceException("Missing required argument '" + name + "'");
		}
		return String.valueOf(value);
	}

	boolean bool(String name, boolean fallback) {
		Object value = values.get(name);
		if (value instanceof Boolean b) {
			return b;
		}
		return value == null ? fallback : Boolean.parseBoolean(String.valueOf(value));
	}

	int integer(String name, int fallback) {
		Object value = values.get(name);
		if (value instanceof Number n) {
			return n.intValue();
		}
		if (value == null) {
			return fallback;
		}
		try {
			return Integer.parseInt(String.valueOf(value).trim());
		}
		catch (NumberFormatException e) {
			throw new WorkspaceException("Argument '" + name + "' must be an integer, got: " + value);
		}
	}

}
