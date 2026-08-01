package dev.mcp.workspace.tools;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;

/** Parses the embedded JSON Schema 2020-12 text blocks each tool declares. */
final class Schemas {

	private Schemas() {
	}

	@SuppressWarnings("unchecked")
	static Map<String, Object> parse(ObjectMapper json, String schema) {
		try {
			return json.readValue(schema, Map.class);
		}
		catch (IOException e) {
			throw new UncheckedIOException("Invalid embedded JSON schema", e);
		}
	}

}
