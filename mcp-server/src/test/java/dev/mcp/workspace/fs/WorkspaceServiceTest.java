package dev.mcp.workspace.fs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import dev.mcp.workspace.config.ServerConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkspaceServiceTest {

	@TempDir
	Path root;

	private WorkspaceService readOnly;

	@BeforeEach
	void setUp() throws IOException {
		Files.createDirectories(root.resolve("src"));
		Files.createDirectories(root.resolve("node_modules/pkg"));
		Files.writeString(root.resolve("src/App.java"), """
				class App {
				    void run() {
				        System.out.println("hello");
				    }
				}
				""");
		Files.writeString(root.resolve("README.md"), "# Demo\nA demo workspace.\n");
		Files.writeString(root.resolve("node_modules/pkg/index.js"), "console.log('hello');\n");
		readOnly = new WorkspaceService(config(false));
	}

	private ServerConfig config(boolean allowWrite) {
		return ServerConfig.of(root, allowWrite);
	}

	@Test
	void listsDirectoryContents() {
		WorkspaceService.Listing listing = readOnly.list(".", false);
		List<String> paths = listing.entries().stream().map(WorkspaceService.Entry::path).toList();

		assertTrue(paths.contains("README.md"));
		assertTrue(paths.contains("src"));
		assertFalse(listing.truncated());
	}

	@Test
	void recursiveListingSkipsDependencyDirectories() {
		WorkspaceService.Listing listing = readOnly.list(".", true);
		List<String> paths = listing.entries().stream().map(WorkspaceService.Entry::path).toList();

		assertTrue(paths.contains("src/App.java"));
		assertFalse(paths.stream().anyMatch(p -> p.startsWith("node_modules/")),
				"node_modules should be pruned, got: " + paths);
	}

	@Test
	void listingTruncatesAtTheConfiguredLimit() throws IOException {
		for (int i = 0; i < 10; i++) {
			Files.writeString(root.resolve("file" + i + ".txt"), "x\n");
		}
		ServerConfig limited = new ServerConfig(root, false, "127.0.0.1", 3000, "/mcp", 1024 * 1024, 200, 3);
		WorkspaceService.Listing listing = new WorkspaceService(limited).list(".", false);

		assertEquals(3, listing.entries().size());
		assertTrue(listing.truncated());
	}

	@Test
	void readsWholeFile() {
		WorkspaceService.FileSlice slice = readOnly.read("README.md", 1, 0);

		assertEquals("README.md", slice.path());
		assertEquals("# Demo\nA demo workspace.\n", slice.content());
		assertEquals(2, slice.totalLines());
		assertFalse(slice.truncated());
	}

	@Test
	void readsABoundedLineRange() {
		WorkspaceService.FileSlice slice = readOnly.read("src/App.java", 2, 3);

		assertEquals("""
				    void run() {
				        System.out.println("hello");
				""", slice.content());
		assertEquals(2, slice.startLine());
		assertEquals(3, slice.endLine());
		assertEquals(5, slice.totalLines());
		assertTrue(slice.truncated());
	}

	@Test
	void rejectsReadsAboveTheSizeLimit() {
		ServerConfig tiny = new ServerConfig(root, false, "127.0.0.1", 3000, "/mcp", 8, 200, 1000);
		WorkspaceException e = assertThrows(WorkspaceException.class,
				() -> new WorkspaceService(tiny).read("README.md", 1, 0));
		assertTrue(e.getMessage().contains("read limit"), e.getMessage());
	}

	@Test
	void rejectsReadingADirectory() {
		assertThrows(WorkspaceException.class, () -> readOnly.read("src", 1, 0));
	}

	@Test
	void rejectsMissingFiles() {
		assertThrows(WorkspaceException.class, () -> readOnly.read("nope.txt", 1, 0));
	}

	@Test
	void searchesLiteralText() {
		WorkspaceService.SearchResult result = readOnly.search(".", "println", false, null, false);

		assertEquals(1, result.hits().size());
		assertEquals("src/App.java", result.hits().get(0).path());
		assertEquals(3, result.hits().get(0).line());
	}

	@Test
	void searchTreatsPatternLiterallyUnlessRegexRequested() {
		assertTrue(readOnly.search(".", "System.out", false, null, false).hits().size() == 1);
		assertTrue(readOnly.search(".", "class\\s+App", true, null, false).hits().size() == 1);
		// The literal string 'class\s+App' appears nowhere, so a non-regex search misses.
		assertTrue(readOnly.search(".", "class\\s+App", false, null, false).hits().isEmpty());
	}

	@Test
	void searchHonoursGlob() {
		// README.md matches on both '# Demo' and 'A demo workspace.'
		assertEquals(2, readOnly.search(".", "demo", false, "*.md", false).hits().size());
		assertTrue(readOnly.search(".", "demo", false, "*.java", false).hits().isEmpty());
	}

	@Test
	void searchHonoursCaseSensitivity() {
		assertEquals(2, readOnly.search(".", "demo", false, "*.md", false).hits().size());
		// Case-sensitively, only the lowercase occurrence on line 2 matches.
		List<WorkspaceService.Hit> sensitive = readOnly.search(".", "demo", false, "*.md", true).hits();
		assertEquals(1, sensitive.size());
		assertEquals(2, sensitive.get(0).line());
	}

	@Test
	void searchSkipsDependencyDirectories() {
		WorkspaceService.SearchResult result = readOnly.search(".", "console.log", false, null, false);
		assertTrue(result.hits().isEmpty(), "node_modules should be pruned, got: " + result.hits());
	}

	@Test
	void searchTruncatesAtTheConfiguredLimit() {
		ServerConfig limited = new ServerConfig(root, false, "127.0.0.1", 3000, "/mcp", 1024 * 1024, 1, 1000);
		WorkspaceService.SearchResult result = new WorkspaceService(limited).search(".", "e", false, null, false);

		assertEquals(1, result.hits().size());
		assertTrue(result.truncated());
	}

	@Test
	void rejectsInvalidRegularExpressions() {
		assertThrows(WorkspaceException.class, () -> readOnly.search(".", "[unclosed", true, null, false));
	}

	@Test
	void writesAreRefusedWhenDisabled() {
		WorkspaceException e = assertThrows(WorkspaceException.class,
				() -> readOnly.write("new.txt", "content", false, false));
		assertTrue(e.getMessage().contains("--allow-write"), e.getMessage());
	}

	@Test
	void writesCreateFilesWhenEnabled() {
		WorkspaceService writable = new WorkspaceService(config(true));
		WorkspaceService.WriteResult result = writable.write("notes/new.txt", "hello\n", true, false);

		assertTrue(result.created());
		assertEquals("notes/new.txt", result.path());
		assertEquals(6, result.bytesWritten());
		assertEquals("hello\n", writable.read("notes/new.txt", 1, 0).content());
	}

	@Test
	void writesRefuseToClobberWithoutOverwrite() {
		WorkspaceService writable = new WorkspaceService(config(true));
		WorkspaceException e = assertThrows(WorkspaceException.class,
				() -> writable.write("README.md", "replaced\n", false, false));
		assertTrue(e.getMessage().contains("overwrite=true"), e.getMessage());
	}

	@Test
	void writesReplaceExistingFilesWithOverwrite() {
		WorkspaceService writable = new WorkspaceService(config(true));
		WorkspaceService.WriteResult result = writable.write("README.md", "replaced\n", false, true);

		assertFalse(result.created());
		assertEquals("replaced\n", writable.read("README.md", 1, 0).content());
	}

	@Test
	void writesCannotEscapeTheSandbox() {
		WorkspaceService writable = new WorkspaceService(config(true));
		assertThrows(WorkspaceException.class, () -> writable.write("../escaped.txt", "nope\n", true, true));
	}

	@Test
	void describesAPath() {
		WorkspaceService.Info info = readOnly.info("src/App.java");

		assertEquals("src/App.java", info.path());
		assertEquals("file", info.type());
		assertTrue(info.readable());
		assertFalse(info.writable(), "writable must reflect the server's write policy, not just file permissions");
	}

	@Test
	void enumeratesPathsForCompletion() {
		List<String> paths = readOnly.allPaths(1000);

		assertTrue(paths.contains("README.md"));
		assertTrue(paths.contains("src/App.java"));
		assertFalse(paths.stream().anyMatch(p -> p.startsWith("node_modules/")));
	}

}
