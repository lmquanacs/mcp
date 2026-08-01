package dev.mcp.client

import dev.mcp.client.model.CallToolResult
import dev.mcp.client.model.CompletionRef
import dev.mcp.client.model.ResponseMeta
import dev.mcp.client.transport.McpProtocolException
import java.net.URI

/**
 * Drives every feature kind of the workspace MCP server once each: discovery, tools,
 * resources, resource templates, prompts, and completion — plus a look at how a sandbox
 * refusal and an unknown method surface to a client, and the `_meta`/`resultType` envelope
 * that comes back with every one of those calls. Run against a live server:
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
        "server/discover -> ${discovery.value.serverInfo.name} ${discovery.value.serverInfo.version} " +
            "(supports ${discovery.value.supportedVersions})"
    )
    discovery.value.instructions?.let { println(trim(it, 200)) }
    println("  ${metaLine(discovery.meta)}")
    println()

    val tools = client.listTools()
    println("tools/list -> ${tools.value.size} tool(s)")
    tools.value.forEach { println("  - ${it.name}: ${it.description}") }
    println("  ${metaLine(tools.meta)}")
    println()

    val listing = client.callTool("list_directory", mapOf("path" to ".", "recursive" to false))
    println("tools/call list_directory(.) -> ${describe(listing.value)}")
    println("  ${metaLine(listing.meta)}")
    val firstFile = firstFileFrom(listing.value)
    println()

    val resources = client.listResources()
    println("resources/list -> ${resources.value.size} resource(s)")
    resources.value.forEach { println("  - ${it.uri} (${it.name})") }
    println("  ${metaLine(resources.meta)}")

    val templates = client.listResourceTemplates()
    println("resources/templates/list -> ${templates.value.size} template(s)")
    templates.value.forEach { println("  - ${it.uriTemplate}") }
    println("  ${metaLine(templates.meta)}")
    println()

    val manifest = client.readResource("workspace://manifest")
    println("resources/read workspace://manifest ->")
    println(trim(manifest.value.contents[0].text, 300))
    println("  ${metaLine(manifest.meta)}")
    println()

    if (firstFile != null) {
        val file = client.readResource("workspace://files/$firstFile")
        println("resources/read workspace://files/$firstFile ->")
        println(trim(file.value.contents[0].text, 200))
        println("  ${metaLine(file.meta)}")
        println()
    }

    val prompts = client.listPrompts()
    println("prompts/list -> ${prompts.value.size} prompt(s)")
    prompts.value.forEach { println("  - ${it.name}: ${it.description}") }
    println("  ${metaLine(prompts.meta)}")
    println()

    if (firstFile != null) {
        val summary = client.getPrompt("summarize_file", mapOf("path" to firstFile))
        println("prompts/get summarize_file($firstFile) ->")
        println(trim(summary.value.messages[0].content.text, 300))
        println("  ${metaLine(summary.meta)}")
        println()
    }

    val completion = client.complete(CompletionRef.resource("workspace://files/{path}"), "path", "")
    println("completion/complete workspace://files/{path}, path='' -> ${completion.value.completion.values}")
    println("  ${metaLine(completion.meta)}")
    println()

    println("--- error handling ---")
    val escape = client.callTool("read_file", mapOf("path" to "../../../etc/passwd"))
    println("tools/call read_file(../../../etc/passwd) isError=${escape.value.isError} -> ${describe(escape.value)}")
    println("  ${metaLine(escape.meta)}")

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

/** One-line rendering of the `_meta`/`resultType` envelope every JSON-RPC result carries. */
private fun metaLine(meta: ResponseMeta): String {
    val server = meta.serverInfo?.let { "${it.name}@${it.version}" } ?: "?"
    val cache = if (meta.ttlMs != null) " ttlMs=${meta.ttlMs} cacheScope=${meta.cacheScope}" else ""
    return "meta: resultType=${meta.resultType} serverInfo=$server$cache"
}

private fun trim(text: String?, maxLength: Int): String {
    if (text == null) {
        return ""
    }
    val oneLine = text.replace("\n", " ").trim()
    return if (oneLine.length <= maxLength) oneLine else oneLine.substring(0, maxLength) + "..."
}
