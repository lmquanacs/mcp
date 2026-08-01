package dev.mcp.workspace.fs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PathGuardTest {

	@TempDir
	Path root;

	private PathGuard guard;

	@BeforeEach
	void setUp() throws IOException {
		Files.createDirectories(root.resolve("src/main"));
		Files.writeString(root.resolve("src/main/App.java"), "class App {}\n");
		guard = new PathGuard(root);
	}

	@Test
	void resolvesPathsInsideTheSandbox() {
		assertEquals(root.resolve("src/main/App.java"), guard.resolve("src/main/App.java"));
	}

	@Test
	void treatsBlankAndDotAsTheRoot() {
		assertEquals(root, guard.resolve(null));
		assertEquals(root, guard.resolve(""));
		assertEquals(root, guard.resolve("."));
	}

	@Test
	void rejectsTraversalAboveTheRoot() {
		assertThrows(WorkspaceException.class, () -> guard.resolve("../secrets.txt"));
		assertThrows(WorkspaceException.class, () -> guard.resolve("src/../../secrets.txt"));
		assertThrows(WorkspaceException.class, () -> guard.resolve("src/main/../../../etc/passwd"));
	}

	@Test
	void allowsTraversalThatStaysInsideTheRoot() {
		assertEquals(root.resolve("src/main/App.java"), guard.resolve("src/main/../main/App.java"));
	}

	@Test
	void rejectsAbsolutePaths() {
		WorkspaceException e = assertThrows(WorkspaceException.class, () -> guard.resolve("/etc/passwd"));
		assertTrue(e.getMessage().contains("absolute"), e.getMessage());
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void rejectsSymlinksPointingOutsideTheRoot() throws IOException {
		Path outside = Files.createTempDirectory("outside");
		Path secret = outside.resolve("secret.txt");
		Files.writeString(secret, "classified\n");
		Files.createSymbolicLink(root.resolve("escape.txt"), secret);

		assertThrows(WorkspaceException.class, () -> guard.resolve("escape.txt"));
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void rejectsPathsReachedThroughAnEscapingDirectorySymlink() throws IOException {
		Path outside = Files.createTempDirectory("outside-dir");
		Files.writeString(outside.resolve("secret.txt"), "classified\n");
		Files.createSymbolicLink(root.resolve("link"), outside);

		assertThrows(WorkspaceException.class, () -> guard.resolve("link/secret.txt"));
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void allowsSymlinksThatStayInsideTheRoot() throws IOException {
		Files.createSymbolicLink(root.resolve("alias.java"), root.resolve("src/main/App.java"));
		assertEquals(root.resolve("alias.java"), guard.resolve("alias.java"));
	}

	@Test
	void relativizesBackToClientFacingPaths() {
		assertEquals("src/main/App.java", guard.relativize(root.resolve("src/main/App.java")));
		assertEquals(".", guard.relativize(root));
	}

	@Test
	void allowsPathsThatDoNotExistYet() {
		assertEquals(root.resolve("new/file.txt"), guard.resolve("new/file.txt"));
	}

}
