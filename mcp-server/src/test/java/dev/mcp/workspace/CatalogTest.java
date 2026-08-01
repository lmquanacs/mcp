package dev.mcp.workspace;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.mcp.workspace.config.ServerConfig;
import dev.mcp.workspace.core.FeatureCatalog;
import dev.mcp.workspace.core.FeatureContext;
import dev.mcp.workspace.core.Features;
import dev.mcp.workspace.fs.WorkspaceService;
import dev.mcp.workspace.protocol.CallToolResult;
import dev.mcp.workspace.protocol.CompleteResult;
import dev.mcp.workspace.protocol.GetPromptResult;
import dev.mcp.workspace.protocol.ReadResourceResult;
import dev.mcp.workspace.prompts.WorkspacePrompts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises the feature catalog through the same shapes the MCP protocol uses, without
 * standing up a transport.
 */
class CatalogTest {

	@TempDir
	Path root;

	private final ObjectMapper json = new ObjectMapper();

	private final FeatureContext ctx = FeatureContext.local();

	private FeatureCatalog readOnlyCatalog;

	@BeforeEach
	void setUp() throws IOException {
		Files.createDirectories(root.resolve("src"));
		Files.writeString(root.resolve("src/App.java"), "class App {\n    // TODO: implement\n}\n");
		Files.writeString(root.resolve("README.md"), "# Demo\n");
		readOnlyCatalog = Main.buildCatalog(new WorkspaceService(config(false)), json);
	}

	private ServerConfig config(boolean allowWrite) {
		return ServerConfig.of(root, allowWrite);
	}

	// --- capabilities -------------------------------------------------------------

	@Test
	void capabilitiesReflectTheCatalogContents() {
		var capabilities = readOnlyCatalog.capabilities();

		assertNotNull(capabilities.tools());
		assertNotNull(capabilities.resources());
		assertNotNull(capabilities.prompts());
		assertNotNull(capabilities.completions());
	}

	// --- tools --------------------------------------------------------------------

	@Test
	void writeToolIsAbsentUnlessWritesAreEnabled() {
		assertTrue(toolNames(readOnlyCatalog).stream().noneMatch("write_file"::equals));

		FeatureCatalog writable = Main.buildCatalog(new WorkspaceService(config(true)), json);
		assertTrue(toolNames(writable).contains("write_file"));
	}

	@Test
	void everyToolDeclaresAnInputSchemaAndAnnotations() {
		for (Features.ToolFeature tool : readOnlyCatalog.tools()) {
			assertNotNull(tool.descriptor().inputSchema(), tool.descriptor().name() + " must declare an input schema");
			assertNotNull(tool.descriptor().outputSchema(),
					tool.descriptor().name() + " must declare an output schema");
			assertNotNull(tool.descriptor().annotations(), tool.descriptor().name() + " must declare annotations");
			assertNotNull(tool.descriptor().description(), tool.descriptor().name() + " must have a description");
		}
	}

	@Test
	void readOnlyToolsAreAnnotatedAsReadOnly() {
		for (Features.ToolFeature tool : readOnlyCatalog.tools()) {
			assertTrue(tool.descriptor().annotations().readOnlyHint(),
					tool.descriptor().name() + " is registered on a read-only server and must be annotated read-only");
		}
	}

	@Test
	void readFileReturnsTextAndStructuredContent() {
		CallToolResult result = call(readOnlyCatalog, "read_file", Map.of("path", "README.md"));

		assertFalse(result.isError());
		assertTrue(textOf(result).contains("# Demo"));

		Map<String, Object> structured = result.structuredContent();
		assertEquals("README.md", structured.get("path"));
		assertEquals(1, ((Number) structured.get("totalLines")).intValue());
	}

	@Test
	void searchToolReportsFileAndLine() {
		CallToolResult result = call(readOnlyCatalog, "search_text", Map.of("pattern", "TODO"));

		assertFalse(result.isError());
		assertTrue(textOf(result).contains("src/App.java:2"), textOf(result));
	}

	@Test
	void sandboxEscapeIsReportedAsAToolErrorNotAnException() {
		CallToolResult result = call(readOnlyCatalog, "read_file", Map.of("path", "../../etc/passwd"));

		assertTrue(result.isError());
		assertTrue(textOf(result).contains("outside the workspace root"), textOf(result));
	}

	@Test
	void missingRequiredArgumentIsReportedAsAToolError() {
		CallToolResult result = call(readOnlyCatalog, "read_file", Map.of());

		assertTrue(result.isError());
		assertTrue(textOf(result).contains("path"), textOf(result));
	}

	@Test
	void writeToolRoundTripsThroughTheCatalog() {
		FeatureCatalog writable = Main.buildCatalog(new WorkspaceService(config(true)), json);
		CallToolResult written = call(writable, "write_file",
				Map.of("path", "notes/todo.md", "content", "- ship it\n", "createDirectories", true));

		assertFalse(written.isError(), textOf(written));
		assertTrue(textOf(written).startsWith("Created notes/todo.md"));
		assertEquals("- ship it\n", Files.exists(root.resolve("notes/todo.md")) ? readFile("notes/todo.md") : null);
	}

	// --- resources ----------------------------------------------------------------

	@Test
	void manifestResourceDescribesTheSandbox() {
		var resource = readOnlyCatalog.resources().get(0);
		ReadResourceResult result = resource.read(ctx, resource.descriptor().uri());

		String body = result.contents().get(0).text();
		assertTrue(body.contains("\"allowWrite\":false"), body);
		assertTrue(body.contains(root.toString()), body);
	}

	@Test
	void fileTemplateResolvesAUriToFileContents() {
		var template = readOnlyCatalog.resourceTemplates().get(0);
		ReadResourceResult result = template.read(ctx, "workspace://files/src/App.java");

		assertEquals("class App {\n    // TODO: implement\n}\n", result.contents().get(0).text());
	}

	// --- prompts ------------------------------------------------------------------

	@Test
	void summarizePromptEmbedsTheFileContents() {
		var prompt = promptNamed(WorkspacePrompts.SUMMARIZE_FILE);
		GetPromptResult result = prompt.get(ctx, Map.of("path", "src/App.java", "audience", "a reviewer"));

		assertEquals(1, result.messages().size());
		assertEquals("user", result.messages().get(0).role());
		String text = result.messages().get(0).content().text();
		assertTrue(text.contains("a reviewer"), text);
		assertTrue(text.contains("class App {"), text);
	}

	@Test
	void explainPromptHonoursALineRange() {
		var prompt = promptNamed(WorkspacePrompts.EXPLAIN_CODE);
		GetPromptResult result = prompt.get(ctx,
				Map.of("path", "src/App.java", "startLine", 2, "endLine", 2, "focus", "naming"));

		String text = result.messages().get(0).content().text();
		assertTrue(text.contains("naming"), text);
		assertTrue(text.contains("// TODO: implement"), text);
		assertFalse(text.contains("class App {"), text);
	}

	// --- completions --------------------------------------------------------------

	@Test
	void pathCompletionFiltersByPrefix() {
		var completion = readOnlyCatalog.completions().get(0);
		CompleteResult result = completion.complete(ctx, "path", "src/");

		assertEquals(List.of("src/App.java"), result.completion().values());
		assertEquals(1, result.completion().total());
		assertFalse(result.completion().hasMore());
	}

	@Test
	void completionIgnoresArgumentsItDoesNotHandle() {
		var completion = readOnlyCatalog.completions().get(0);
		CompleteResult result = completion.complete(ctx, "audience", "a re");

		assertTrue(result.completion().values().isEmpty());
	}

	// --- helpers ------------------------------------------------------------------

	private List<String> toolNames(FeatureCatalog catalog) {
		return catalog.tools().stream().map(tool -> tool.descriptor().name()).toList();
	}

	private CallToolResult call(FeatureCatalog catalog, String name, Map<String, Object> arguments) {
		Features.ToolFeature tool = catalog.tools()
			.stream()
			.filter(candidate -> candidate.descriptor().name().equals(name))
			.findFirst()
			.orElseThrow(() -> new AssertionError("No such tool: " + name));
		return tool.call(ctx, arguments);
	}

	private Features.PromptFeature promptNamed(String name) {
		Optional<Features.PromptFeature> prompt = readOnlyCatalog.prompts()
			.stream()
			.filter(candidate -> candidate.descriptor().name().equals(name))
			.findFirst();
		return prompt.orElseThrow(() -> new AssertionError("No such prompt: " + name));
	}

	private static String textOf(CallToolResult result) {
		return result.content().get(0).text();
	}

	private String readFile(String relative) {
		try {
			return Files.readString(root.resolve(relative));
		}
		catch (IOException e) {
			throw new AssertionError(e);
		}
	}

}
