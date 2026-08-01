package dev.mcp.workspace.resources;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UriTemplateMatcherTest {

	private final UriTemplateMatcher matcher = new UriTemplateMatcher(WorkspaceResources.FILE_URI_TEMPLATE);

	@Test
	void matchesATopLevelFile() {
		assertTrue(matcher.matches("workspace://files/README.md"));
		assertEquals(Map.of("path", "README.md"), matcher.extractVariableValues("workspace://files/README.md"));
	}

	@Test
	void matchesANestedPath() {
		assertTrue(matcher.matches("workspace://files/src/main/java/App.java"));
		assertEquals(Map.of("path", "src/main/java/App.java"),
				matcher.extractVariableValues("workspace://files/src/main/java/App.java"));
	}

	@Test
	void doesNotMatchADifferentPrefix() {
		assertFalse(matcher.matches("workspace://manifest"));
		assertFalse(matcher.matches("other://files/README.md"));
	}

	@Test
	void doesNotMatchAnEmptyPath() {
		assertFalse(matcher.matches("workspace://files/"));
	}

	@Test
	void exposesItsVariableNames() {
		assertEquals(List.of("path"), matcher.variableNames());
	}

	@Test
	void recognisesTemplatesAndConcreteUris() {
		assertTrue(UriTemplateMatcher.isUriTemplate("workspace://files/{path}"));
		assertFalse(UriTemplateMatcher.isUriTemplate("workspace://files/README.md"));
	}

}
