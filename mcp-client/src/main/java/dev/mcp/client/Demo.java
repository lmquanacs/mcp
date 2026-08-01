package dev.mcp.client;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import dev.mcp.client.model.CallToolResult;
import dev.mcp.client.model.CompleteResult;
import dev.mcp.client.model.CompletionRef;
import dev.mcp.client.model.Discovery;
import dev.mcp.client.model.GetPromptResult;
import dev.mcp.client.model.ReadResourceResult;
import dev.mcp.client.model.Resource;
import dev.mcp.client.model.ResourceTemplate;
import dev.mcp.client.model.Prompt;
import dev.mcp.client.model.Tool;
import dev.mcp.client.transport.McpProtocolException;

/**
 * Drives every feature kind of the workspace MCP server once each: discovery, tools,
 * resources, resource templates, prompts, and completion — plus a look at how a sandbox
 * refusal and an unknown method surface to a client. Run against a live server:
 *
 * <pre>{@code
 * ./gradlew run --args="--url http://127.0.0.1:3000/mcp"
 * }</pre>
 */
public final class Demo {

	public static void main(String[] args) throws Exception {
		URI endpoint = URI.create(argValue(args, "--url", "http://127.0.0.1:3000/mcp"));
		System.out.println("Connecting to " + endpoint);
		System.out.println();

		McpClient client = new McpClient(endpoint);

		// Protocol version 2026-07-28 has no initialize handshake — every request below
		// carries its own version and capabilities. server/discover is just a convenient,
		// optional way to see what the server supports before making any other call.
		Discovery discovery = client.discover();
		System.out.println("server/discover -> " + discovery.serverInfo().name() + " " + discovery.serverInfo().version()
				+ " (supports " + discovery.supportedVersions() + ")");
		if (discovery.instructions() != null) {
			System.out.println(trim(discovery.instructions(), 200));
		}
		System.out.println();

		List<Tool> tools = client.listTools();
		System.out.println("tools/list -> " + tools.size() + " tool(s)");
		tools.forEach(t -> System.out.println("  - " + t.name() + ": " + t.description()));
		System.out.println();

		CallToolResult listing = client.callTool("list_directory", Map.of("path", ".", "recursive", false));
		System.out.println("tools/call list_directory(.) -> " + describe(listing));
		String firstFile = firstFileFrom(listing);
		System.out.println();

		List<Resource> resources = client.listResources();
		System.out.println("resources/list -> " + resources.size() + " resource(s)");
		resources.forEach(r -> System.out.println("  - " + r.uri() + " (" + r.name() + ")"));

		List<ResourceTemplate> templates = client.listResourceTemplates();
		System.out.println("resources/templates/list -> " + templates.size() + " template(s)");
		templates.forEach(t -> System.out.println("  - " + t.uriTemplate()));
		System.out.println();

		ReadResourceResult manifest = client.readResource("workspace://manifest");
		System.out.println("resources/read workspace://manifest ->");
		System.out.println(trim(manifest.contents().get(0).text(), 300));
		System.out.println();

		if (firstFile != null) {
			ReadResourceResult file = client.readResource("workspace://files/" + firstFile);
			System.out.println("resources/read workspace://files/" + firstFile + " ->");
			System.out.println(trim(file.contents().get(0).text(), 200));
			System.out.println();
		}

		List<Prompt> prompts = client.listPrompts();
		System.out.println("prompts/list -> " + prompts.size() + " prompt(s)");
		prompts.forEach(p -> System.out.println("  - " + p.name() + ": " + p.description()));
		System.out.println();

		if (firstFile != null) {
			GetPromptResult summary = client.getPrompt("summarize_file", Map.of("path", firstFile));
			System.out.println("prompts/get summarize_file(" + firstFile + ") ->");
			System.out.println(trim(summary.messages().get(0).content().text(), 300));
			System.out.println();
		}

		CompleteResult completion = client.complete(CompletionRef.resource("workspace://files/{path}"), "path", "");
		System.out.println(
				"completion/complete workspace://files/{path}, path='' -> " + completion.completion().values());
		System.out.println();

		System.out.println("--- error handling ---");
		CallToolResult escape = client.callTool("read_file", Map.of("path", "../../../etc/passwd"));
		System.out.println("tools/call read_file(../../../etc/passwd) isError=" + escape.isError() + " -> "
				+ describe(escape));

		try {
			client.callTool("does_not_exist", Map.of());
		}
		catch (McpProtocolException e) {
			System.out.println("tools/call does_not_exist -> JSON-RPC error " + e.code() + ": " + e.getMessage());
		}
	}

	private static String argValue(String[] args, String flag, String defaultValue) {
		for (int i = 0; i < args.length; i++) {
			if (args[i].equals(flag) && i + 1 < args.length) {
				return args[i + 1];
			}
			String prefix = flag + "=";
			if (args[i].startsWith(prefix)) {
				return args[i].substring(prefix.length());
			}
		}
		return defaultValue;
	}

	private static String describe(CallToolResult result) {
		return result.content().stream().map(c -> c.text() != null ? c.text() : String.valueOf(c.type())).map(t -> trim(t, 200)).collect(Collectors.joining(" | "));
	}

	@SuppressWarnings("unchecked")
	private static String firstFileFrom(CallToolResult listing) {
		if (listing.structuredContent() == null) {
			return null;
		}
		Object entriesObj = listing.structuredContent().get("entries");
		if (!(entriesObj instanceof List<?> entries)) {
			return null;
		}
		for (Object entryObj : entries) {
			if (entryObj instanceof Map<?, ?> entry && "file".equals(entry.get("type"))) {
				return String.valueOf(entry.get("path"));
			}
		}
		return null;
	}

	private static String trim(String text, int maxLength) {
		if (text == null) {
			return "";
		}
		String oneLine = text.replace("\n", " ").strip();
		return oneLine.length() <= maxLength ? oneLine : oneLine.substring(0, maxLength) + "...";
	}

	private Demo() {
	}

}
