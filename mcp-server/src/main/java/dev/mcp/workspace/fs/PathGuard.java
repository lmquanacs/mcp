package dev.mcp.workspace.fs;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

/**
 * Confines every filesystem access to a single sandbox root.
 *
 * <p>
 * Two escapes have to be blocked, and they need different checks:
 * <ul>
 * <li><b>Traversal</b> ({@code ../../etc/passwd}) is caught by normalising the resolved
 * path and requiring it to start with the root.</li>
 * <li><b>Symlinks</b> pointing outside the sandbox survive normalisation, because
 * {@link Path#normalize()} is purely lexical. Those are caught by additionally comparing
 * the {@link Path#toRealPath} of the nearest existing ancestor against the real root.</li>
 * </ul>
 * Absolute inputs are rejected outright rather than silently re-rooted, so a client can
 * never be confused about which file it addressed.
 */
public final class PathGuard {

	private final Path root;

	private final Path realRoot;

	public PathGuard(Path root) {
		this.root = root.toAbsolutePath().normalize();
		if (!Files.isDirectory(this.root)) {
			throw new IllegalArgumentException("Workspace root is not a directory: " + this.root);
		}
		try {
			this.realRoot = this.root.toRealPath();
		}
		catch (IOException e) {
			throw new UncheckedIOException("Cannot resolve workspace root: " + this.root, e);
		}
	}

	public Path root() {
		return root;
	}

	/**
	 * Resolves a client-supplied relative path against the sandbox root.
	 * @param relative path relative to the root; {@code null}, {@code ""} and {@code "."}
	 * all mean the root itself
	 * @return the absolute, normalised, sandbox-confined path
	 * @throws WorkspaceException if the path is absolute or escapes the sandbox
	 */
	public Path resolve(String relative) {
		String candidate = (relative == null || relative.isBlank()) ? "." : relative.trim();

		Path requested = Path.of(candidate);
		if (requested.isAbsolute()) {
			throw WorkspaceException.invalidPath(candidate, "absolute paths are not accepted; use a path relative "
					+ "to the workspace root");
		}

		Path resolved = root.resolve(requested).normalize();
		if (!resolved.startsWith(root)) {
			throw WorkspaceException.outsideSandbox(candidate);
		}
		if (!realPathWithinSandbox(resolved)) {
			throw WorkspaceException.outsideSandbox(candidate);
		}
		return resolved;
	}

	/** Renders an in-sandbox path the way clients address it: relative, {@code /}-separated. */
	public String relativize(Path absolute) {
		Path relative = root.relativize(absolute);
		String text = relative.toString().replace(absolute.getFileSystem().getSeparator(), "/");
		return text.isEmpty() ? "." : text;
	}

	/**
	 * Walks up to the nearest existing ancestor and resolves symlinks there. Checking the
	 * ancestor (rather than the target) means paths that do not exist yet — the common
	 * case for writes — are still validated against real, on-disk locations.
	 */
	private boolean realPathWithinSandbox(Path resolved) {
		Path existing = resolved;
		while (existing != null && !Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) {
			existing = existing.getParent();
		}
		if (existing == null) {
			return false;
		}
		try {
			Path real = existing.toRealPath();
			if (!real.startsWith(realRoot)) {
				return false;
			}
			// A symlink at the leaf resolves elsewhere even when its parent is in-sandbox.
			if (Files.isSymbolicLink(resolved)) {
				return resolved.toRealPath().startsWith(realRoot);
			}
			return true;
		}
		catch (IOException e) {
			return false;
		}
	}

}
