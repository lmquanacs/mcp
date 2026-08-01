package dev.mcp.client

import dev.mcp.client.model.CallToolResult
import dev.mcp.client.model.CompletionRef
import dev.mcp.client.transport.McpProtocolException
import java.net.URI

/**
 * Drives every feature kind of the workspace MCP server once each: discovery, tools,
 * resources, resource templates, prompts, and completion — plus a look at how a sandbox
 * refusal and an unknown method surface to a client. Run against a live server:
 *
 * ```
 * ./gradlew run --args="--url http://127.0.0.1:3000/mcp"
 * ```
 */
fun main(args: Array<String>) {
    val endpoint = URI.create(argValue(args, "--url", "http://127.0.0.1:3000/mcp"))
    println("Connecting to $endpoint")
    println()

    val client = McpClient(endpoint)

    // Protocol version 2026-07-28 has no initialize handshake — every request below
    // carries its own version and capabilities. server/discover is just a convenient,
    // optional way to see what the server supports before making any other call.
    val discovery = client.discover()
    println(
        "server/discover -> ${discovery.serverInfo.name} ${discovery.serverInfo.version} " +
            "(supports ${discovery.supportedVersions})"
    )
    discovery.instructions?.let { println(trim(it, 200)) }
    println()

    val tools = client.listTools()
    println("tools/list -> ${tools.size} tool(s)")
    tools.forEach { println("  - ${it.name}: ${it.description}") }
    println()

    val listing = client.callTool("list_directory", mapOf("path" to ".", "recursive" to false))
    println("tools/call list_directory(.) -> ${describe(listing)}")
    val firstFile = firstFileFrom(listing)
    println()

    val resources = client.listResources()
    println("resources/list -> ${resources.size} resource(s)")
    resources.forEach { println("  - ${it.uri} (${it.name})") }

    val templates = client.listResourceTemplates()
    println("resources/templates/list -> ${templates.size} template(s)")
    templates.forEach { println("  - ${it.uriTemplate}") }
    println()

    val manifest = client.readResource("workspace://manifest")
    println("resources/read workspace://manifest ->")
    println(trim(manifest.contents[0].text, 300))
    println()

    if (firstFile != null) {
        val file = client.readResource("workspace://files/$firstFile")
        println("resources/read workspace://files/$firstFile ->")
        println(trim(file.contents[0].text, 200))
        println()
    }

    val prompts = client.listPrompts()
    println("prompts/list -> ${prompts.size} prompt(s)")
    prompts.forEach { println("  - ${it.name}: ${it.description}") }
    println()

    if (firstFile != null) {
        val summary = client.getPrompt("summarize_file", mapOf("path" to firstFile))
        println("prompts/get summarize_file($firstFile) ->")
        println(trim(summary.messages[0].content.text, 300))
        println()
    }

    val completion = client.complete(CompletionRef.resource("workspace://files/{path}"), "path", "")
    println("completion/complete workspace://files/{path}, path='' -> ${completion.completion.values}")
    println()

    println("--- error handling ---")
    val escape = client.callTool("read_file", mapOf("path" to "../../../etc/passwd"))
    println("tools/call read_file(../../../etc/passwd) isError=${escape.isError} -> ${describe(escape)}")

    try {
        client.callTool("does_not_exist", emptyMap())
    } catch (e: McpProtocolException) {
        println("tools/call does_not_exist -> JSON-RPC error ${e.code}: ${e.message}")
    }
}

private fun argValue(args: Array<String>, flag: String, defaultValue: String): String {
    for (i in args.indices) {
        if (args[i] == flag && i + 1 < args.size) {
            return args[i + 1]
        }
        val prefix = "$flag="
        if (args[i].startsWith(prefix)) {
            return args[i].substring(prefix.length)
        }
    }
    return defaultValue
}

private fun describe(result: CallToolResult): String =
    result.content.joinToString(" | ") { trim(it.text ?: it.type.toString(), 200) }

@Suppress("UNCHECKED_CAST")
private fun firstFileFrom(listing: CallToolResult): String? {
    val entries = listing.structuredContent?.get("entries") as? List<*> ?: return null
    for (entryObj in entries) {
        val entry = entryObj as? Map<*, *> ?: continue
        if (entry["type"] == "file") {
            return entry["path"].toString()
        }
    }
    return null
}

private fun trim(text: String?, maxLength: Int): String {
    if (text == null) {
        return ""
    }
    val oneLine = text.replace("\n", " ").trim()
    return if (oneLine.length <= maxLength) oneLine else oneLine.substring(0, maxLength) + "..."
}
