package dev.mcp.workspace.fs;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Stream;

import dev.mcp.workspace.config.ServerConfig;

/**
 * Read and write operations over the sandboxed workspace.
 *
 * <p>
 * All results are bounded: directory listings, search hits and file reads each stop at a
 * configured limit and report truncation, so no single tool call can return an unbounded
 * payload into a model's context window.
 */
public final class WorkspaceService {

	/** Directories never worth walking into for a code workspace. */
	private static final List<String> PRUNED_DIRECTORIES = List.of(".git", "node_modules", "build", "dist", "target",
			".gradle", ".idea", ".venv", "__pycache__");

	private final PathGuard guard;

	private final ServerConfig config;

	public WorkspaceService(ServerConfig config) {
		this.config = config;
		this.guard = new PathGuard(config.root());
	}

	public PathGuard guard() {
		return guard;
	}

	public ServerConfig config() {
		return config;
	}

	// --- entries -----------------------------------------------------------------

	public record Entry(String path, String type, long size, String modified) {
	}

	public record Listing(String path, List<Entry> entries, boolean truncated) {
	}

	public Listing list(String relativePath, boolean recursive) {
		Path dir = guard.resolve(relativePath);
		if (!Files.exists(dir)) {
			throw WorkspaceException.notFound(guard.relativize(dir));
		}
		if (!Files.isDirectory(dir)) {
			throw WorkspaceException.notADirectory(guard.relativize(dir));
		}

		List<Entry> entries = new ArrayList<>();
		boolean[] truncated = { false };
		int limit = config.maxDirectoryEntries();

		try {
			if (recursive) {
				Files.walkFileTree(dir, new SimpleFileVisitor<>() {
					@Override
					public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attrs) {
						if (!directory.equals(dir) && isPruned(directory)) {
							return FileVisitResult.SKIP_SUBTREE;
						}
						if (!directory.equals(dir) && !add(entries, directory, attrs, limit, truncated)) {
							return FileVisitResult.TERMINATE;
						}
						return FileVisitResult.CONTINUE;
					}

					@Override
					public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
						return add(entries, file, attrs, limit, truncated) ? FileVisitResult.CONTINUE
								: FileVisitResult.TERMINATE;
					}

					@Override
					public FileVisitResult visitFileFailed(Path file, IOException exc) {
						return FileVisitResult.CONTINUE;
					}
				});
			}
			else {
				try (Stream<Path> children = Files.list(dir)) {
					List<Path> sorted = children.sorted(Comparator.comparing(p -> p.getFileName().toString())).toList();
					for (Path child : sorted) {
						BasicFileAttributes attrs = readAttributes(child);
						if (attrs != null && !add(entries, child, attrs, limit, truncated)) {
							break;
						}
					}
				}
			}
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to list " + guard.relativize(dir), e);
		}

		entries.sort(Comparator.comparing(Entry::path));
		return new Listing(guard.relativize(dir), entries, truncated[0]);
	}

	// --- reads -------------------------------------------------------------------

	public record FileSlice(String path, String content, int startLine, int endLine, int totalLines, boolean truncated) {
	}

	/**
	 * Reads a bounded line range. {@code startLine} is 1-based and inclusive;
	 * {@code endLine} is inclusive. A non-positive {@code endLine} means "to the end of
	 * the file".
	 */
	public FileSlice read(String relativePath, int startLine, int endLine) {
		Path file = requireRegularFile(relativePath);
		long size = sizeOf(file);
		if (size > config.maxFileBytes()) {
			throw WorkspaceException.tooLarge(guard.relativize(file), size, config.maxFileBytes());
		}

		int from = Math.max(1, startLine);
		int to = endLine <= 0 ? Integer.MAX_VALUE : endLine;
		if (to < from) {
			throw new WorkspaceException("endLine (" + endLine + ") must not be smaller than startLine (" + from + ")");
		}

		StringBuilder content = new StringBuilder();
		int totalLines = 0;
		try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			String line;
			while ((line = reader.readLine()) != null) {
				totalLines++;
				if (totalLines >= from && totalLines <= to) {
					content.append(line).append('\n');
				}
			}
		}
		catch (MalformedInputException e) {
			throw new WorkspaceException(
					"File '" + guard.relativize(file) + "' is not valid UTF-8 text and cannot be read as text");
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to read " + guard.relativize(file), e);
		}

		int lastLine = Math.min(to, totalLines);
		return new FileSlice(guard.relativize(file), content.toString(), Math.min(from, totalLines + 1), lastLine,
				totalLines, to < totalLines);
	}

	// --- search ------------------------------------------------------------------

	public record Hit(String path, int line, String text) {
	}

	public record SearchResult(String pattern, List<Hit> hits, int filesScanned, boolean truncated) {
	}

	/**
	 * Scans text files under {@code relativePath} for {@code pattern}.
	 * @param regex when false the pattern is matched literally
	 * @param glob optional filename glob (for example {@code *.java}); null means all
	 * files
	 */
	public SearchResult search(String relativePath, String pattern, boolean regex, String glob, boolean caseSensitive) {
		if (pattern == null || pattern.isEmpty()) {
			throw new WorkspaceException("pattern must not be empty");
		}
		Path base = guard.resolve(relativePath);
		if (!Files.exists(base)) {
			throw WorkspaceException.notFound(guard.relativize(base));
		}

		int flags = caseSensitive ? 0 : Pattern.CASE_INSENSITIVE;
		Pattern compiled;
		try {
			compiled = regex ? Pattern.compile(pattern, flags) : Pattern.compile(Pattern.quote(pattern), flags);
		}
		catch (PatternSyntaxException e) {
			throw new WorkspaceException("Invalid regular expression: " + e.getDescription());
		}

		Pattern globPattern = glob == null || glob.isBlank() ? null : globToRegex(glob);
		List<Hit> hits = new ArrayList<>();
		int[] filesScanned = { 0 };
		boolean[] truncated = { false };

		try {
			Files.walkFileTree(base, new SimpleFileVisitor<>() {
				@Override
				public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attrs) {
					return isPruned(directory) && !directory.equals(base) ? FileVisitResult.SKIP_SUBTREE
							: FileVisitResult.CONTINUE;
				}

				@Override
				public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
					if (!attrs.isRegularFile() || attrs.size() > config.maxFileBytes()) {
						return FileVisitResult.CONTINUE;
					}
					String name = file.getFileName().toString();
					if (globPattern != null && !globPattern.matcher(name).matches()) {
						return FileVisitResult.CONTINUE;
					}
					filesScanned[0]++;
					return scanFile(file, compiled, hits, truncated) ? FileVisitResult.CONTINUE
							: FileVisitResult.TERMINATE;
				}

				@Override
				public FileVisitResult visitFileFailed(Path file, IOException exc) {
					return FileVisitResult.CONTINUE;
				}
			});
		}
		catch (IOException e) {
			throw new UncheckedIOException("Search failed under " + guard.relativize(base), e);
		}

		return new SearchResult(pattern, hits, filesScanned[0], truncated[0]);
	}

	// --- stat --------------------------------------------------------------------

	public record Info(String path, String type, long size, String modified, boolean readable, boolean writable) {
	}

	public Info info(String relativePath) {
		Path target = guard.resolve(relativePath);
		if (!Files.exists(target)) {
			throw WorkspaceException.notFound(guard.relativize(target));
		}
		BasicFileAttributes attrs = readAttributes(target);
		if (attrs == null) {
			throw WorkspaceException.notFound(guard.relativize(target));
		}
		return new Info(guard.relativize(target), typeOf(attrs), attrs.size(), modifiedOf(attrs),
				Files.isReadable(target), config.allowWrite() && Files.isWritable(target));
	}

	// --- writes ------------------------------------------------------------------

	public record WriteResult(String path, long bytesWritten, boolean created) {
	}

	public WriteResult write(String relativePath, String content, boolean createDirectories, boolean overwrite) {
		if (!config.allowWrite()) {
			throw WorkspaceException.writesDisabled();
		}
		Path file = guard.resolve(relativePath);
		if (Files.isDirectory(file)) {
			throw WorkspaceException.notAFile(guard.relativize(file));
		}
		boolean existed = Files.exists(file);
		if (existed && !overwrite) {
			throw new WorkspaceException(
					"File '" + guard.relativize(file) + "' already exists; pass overwrite=true to replace it");
		}

		byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
		if (bytes.length > config.maxFileBytes()) {
			throw WorkspaceException.tooLarge(guard.relativize(file), bytes.length, config.maxFileBytes());
		}

		try {
			Path parent = file.getParent();
			if (parent != null && !Files.isDirectory(parent)) {
				if (!createDirectories) {
					throw WorkspaceException.notFound(guard.relativize(parent));
				}
				Files.createDirectories(parent);
			}
			Files.write(file, bytes);
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to write " + guard.relativize(file), e);
		}
		return new WriteResult(guard.relativize(file), bytes.length, !existed);
	}

	// --- helpers -----------------------------------------------------------------

	/** Relative paths of every readable text file, used for path autocompletion. */
	public List<String> allPaths(int limit) {
		List<String> paths = new ArrayList<>();
		try {
			Files.walkFileTree(config.root(), new SimpleFileVisitor<>() {
				@Override
				public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attrs) {
					return isPruned(directory) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
				}

				@Override
				public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
					if (attrs.isRegularFile()) {
						paths.add(guard.relativize(file));
					}
					return paths.size() >= limit ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
				}

				@Override
				public FileVisitResult visitFileFailed(Path file, IOException exc) {
					return FileVisitResult.CONTINUE;
				}
			});
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to enumerate workspace files", e);
		}
		paths.sort(Comparator.naturalOrder());
		return paths;
	}

	private Path requireRegularFile(String relativePath) {
		Path file = guard.resolve(relativePath);
		if (!Files.exists(file)) {
			throw WorkspaceException.notFound(guard.relativize(file));
		}
		if (!Files.isRegularFile(file)) {
			throw WorkspaceException.notAFile(guard.relativize(file));
		}
		return file;
	}

	private boolean scanFile(Path file, Pattern pattern, List<Hit> hits, boolean[] truncated) {
		try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			String line;
			int lineNumber = 0;
			while ((line = reader.readLine()) != null) {
				lineNumber++;
				if (pattern.matcher(line).find()) {
					if (hits.size() >= config.maxSearchResults()) {
						truncated[0] = true;
						return false;
					}
					hits.add(new Hit(guard.relativize(file), lineNumber, trim(line)));
				}
			}
			return true;
		}
		catch (MalformedInputException e) {
			return true; // binary file: skip silently
		}
		catch (IOException e) {
			return true;
		}
	}

	private boolean add(List<Entry> entries, Path path, BasicFileAttributes attrs, int limit, boolean[] truncated) {
		if (entries.size() >= limit) {
			truncated[0] = true;
			return false;
		}
		entries.add(new Entry(guard.relativize(path), typeOf(attrs), attrs.size(), modifiedOf(attrs)));
		return true;
	}

	private static boolean isPruned(Path directory) {
		String name = directory.getFileName() == null ? "" : directory.getFileName().toString();
		return PRUNED_DIRECTORIES.contains(name);
	}

	private static BasicFileAttributes readAttributes(Path path) {
		try {
			return Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
		}
		catch (IOException e) {
			return null;
		}
	}

	private static long sizeOf(Path path) {
		try {
			return Files.size(path);
		}
		catch (IOException e) {
			return 0L;
		}
	}

	private static String typeOf(BasicFileAttributes attrs) {
		if (attrs.isDirectory()) {
			return "directory";
		}
		if (attrs.isSymbolicLink()) {
			return "symlink";
		}
		return attrs.isRegularFile() ? "file" : "other";
	}

	private static String modifiedOf(BasicFileAttributes attrs) {
		return Instant.ofEpochMilli(attrs.lastModifiedTime().toMillis()).toString();
	}

	private static String trim(String line) {
		String stripped = line.strip();
		return stripped.length() <= 400 ? stripped : stripped.substring(0, 400) + "…";
	}

	/** Translates a filename glob ({@code *}, {@code ?}) into an anchored regex. */
	private static Pattern globToRegex(String glob) {
		StringBuilder regex = new StringBuilder();
		for (int i = 0; i < glob.length(); i++) {
			char c = glob.charAt(i);
			switch (c) {
				case '*' -> regex.append("[^/]*");
				case '?' -> regex.append('.');
				default -> regex.append(Pattern.quote(String.valueOf(c)));
			}
		}
		return Pattern.compile(regex.toString());
	}

}
