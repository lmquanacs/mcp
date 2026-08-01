# Workspace MCP Server

A Model Context Protocol server that exposes one sandboxed directory tree to an MCP
client over **Streamable HTTP**. Java 17, Gradle, hand-rolled against the
[2026-07-28 specification](https://github.com/modelcontextprotocol/modelcontextprotocol/blob/main/schema/2026-07-28/schema.ts)
directly.

## Protocol version

This server speaks MCP **`2026-07-28`**, the latest published revision. That revision is
a genuine break from what came before it — not an incremental update — and the
[MCP Java SDK](https://github.com/modelcontextprotocol/java-sdk) (2.0.0, June 2026) only
negotiates up to `2025-11-25`. The differences that matter here:

- **No `initialize` handshake.** The protocol is fully stateless: every request carries
  its own protocol version, capabilities, and client identity in
  `params._meta["io.modelcontextprotocol/*"]`, mirrored into HTTP headers
  (`MCP-Protocol-Version`, `Mcp-Method`, `Mcp-Name`) so intermediaries can route and
  validate without parsing the body.
- **`server/discover`** replaces `initialize` as the (optional) way to learn a server's
  supported versions, capabilities and identity up front.
- **Every result carries `resultType`**, and list/read results additionally carry
  `ttlMs`/`cacheScope` as a `CacheableResult`.
- **New error codes**: `HeaderMismatch` (-32020) when a header doesn't match the body,
  `UnsupportedProtocolVersion` (-32022) when the requested version isn't supported.
  Resource-not-found moved from -32002 to the standard -32602 (Invalid params).

Because none of this matches the SDK's request/response model — which has no
`resultType`, no per-request `_meta` requirement, and dispatches through an `initialize`-
scoped session even in its "stateless" mode — this server doesn't depend on the SDK at
all. It talks JSON-RPC directly with Jackson and hosts a single hand-rolled servlet
(`transport/McpServlet`) on Jetty. See [Design](#design) for how that is scoped.

## Quick start

```bash
./gradlew installDist
build/install/workspace-mcp-server/bin/workspace-mcp-server --root /path/to/workspace
```

The endpoint is `POST http://127.0.0.1:3000/mcp`. Every request needs an
`Accept: application/json, text/event-stream` header, an `MCP-Protocol-Version:
2026-07-28` header, an `Mcp-Method` header matching the JSON-RPC method, and — for
`tools/call`, `resources/read`, and `prompts/get` — an `Mcp-Name` header matching the
tool/resource/prompt being addressed. The request body must declare the same protocol
version and an (empty is fine) capabilities object in `params._meta`:

```bash
curl -s -X POST http://127.0.0.1:3000/mcp \
  -H 'Content-Type: application/json' \
  -H 'Accept: application/json, text/event-stream' \
  -H 'MCP-Protocol-Version: 2026-07-28' \
  -H 'Mcp-Method: tools/list' \
  -d '{
    "jsonrpc": "2.0", "id": 1, "method": "tools/list",
    "params": {
      "_meta": {
        "io.modelcontextprotocol/protocolVersion": "2026-07-28",
        "io.modelcontextprotocol/clientCapabilities": {}
      }
    }
  }'
```

### Options

| Flag | Env | Default | Meaning |
| --- | --- | --- | --- |
| `--root PATH` | `MCP_WORKSPACE_ROOT` | cwd | Sandbox root. Nothing outside it is reachable. |
| `--allow-write` | `MCP_ALLOW_WRITE` | off | Registers `write_file`. Off means it is not advertised at all. |
| `--host ADDR` | `MCP_HTTP_HOST` | `127.0.0.1` | Bind address. |
| `--port N` | `MCP_HTTP_PORT` | `3000` | Port. |
| `--endpoint PATH` | `MCP_HTTP_ENDPOINT` | `/mcp` | Endpoint path. |
| `--max-file-bytes N` | | `1048576` | Largest file that can be read. |
| `--max-search-results N` | | `200` | Cap on `search_text` hits. |
| `--max-dir-entries N` | | `1000` | Cap on `list_directory` entries. |

## What it exposes

**Tools** — `list_directory`, `read_file`, `search_text`, `file_info`, and `write_file`
when writes are enabled. Each declares a JSON Schema for input *and* output, carries
behavioural annotations (`readOnlyHint`, `destructiveHint`, …), and returns both a text
block and `structuredContent` so clients get parseable data without giving up readability.

**Resources** — `workspace://manifest` (the sandbox root and its limits) and the template
`workspace://files/{path}` for reading any single file.

**Prompts** — `summarize_file` and `explain_code`. Both resolve the file server-side and
return a ready-to-send message rather than making the model fetch anything first.

**Completions** — path autocompletion for the resource template and for both prompts'
`path` arguments, capped at the 100 values the specification allows with `total` and
`hasMore` reporting what was left out.

**Not implemented**, deliberately: `subscriptions/listen` (this server has no
listChanged/subscribe capability to back it — the workspace is only re-scanned per
request, so there is nothing to push), the Multi Round-Trip Requests pattern / sampling /
elicitation / roots (no feature here needs to ask the client for anything), and the
`x-mcp-header` tool-parameter-to-header mirroring extension (no tool declares it).

## Design

```
Main ──> FeatureCatalog ──> McpServlet (Jetty)
           │                    │
           │                    ├── request validation: Origin, headers, _meta,
           │                    │   protocol version, method routing
           │                    └── response envelope: resultType, ttlMs/cacheScope,
           │                        _meta.serverInfo
           ├── tools/       ToolFeature
           ├── resources/   ResourceFeature, ResourceTemplateFeature
           ├── prompts/     PromptFeature
           └── completion/  CompletionFeature
                    │
                    └── fs/ WorkspaceService ──> PathGuard (sandbox)
```

**Features are written against local interfaces, not any transport's request/response
shapes.** `core/Features.java` defines the four feature kinds with plain Java parameters
(`String`, `Map<String, Object>`) and `dev.mcp.workspace.protocol` result types — no
JSON-RPC envelope, no `resultType`, no `_meta`. `transport/McpServlet` is the only class
that knows how a feature maps onto a JSON-RPC method and the 2026-07-28 wire envelope, so
every feature is unit-testable without standing up a transport (`CatalogTest` does
exactly that).

**Capabilities are derived, never declared.** `FeatureCatalog.capabilities()` is computed
from the catalog contents, so a capability cannot be advertised without a handler behind
it. This is also why `write_file` is *absent* from `tools/list` on a read-only server
rather than present-and-refusing, and why capabilities never set `listChanged`/`subscribe`
— nothing here backs either.

**Two different sandbox escapes, two different checks.** `PathGuard` normalises the
resolved path and requires it to start with the root — that stops `../../etc/passwd`.
Normalisation is purely lexical, so it does nothing about a symlink pointing outside the
sandbox; that is caught separately by comparing `toRealPath()` of the nearest *existing*
ancestor against the real root. Checking the ancestor rather than the target means paths
that do not exist yet — the normal case for writes — are still validated against real
on-disk locations. Absolute inputs are refused outright rather than silently re-rooted.

**Tool failures are results, not protocol errors.** A missing file or a refused path comes
back as `isError: true` with the reason in the content, which is what the specification
asks for: the model can see what went wrong and correct its next call. JSON-RPC errors are
left for malformed requests, header/body mismatches, unsupported protocol versions, and
unknown tools/resources/prompts.

**Everything is bounded.** Directory listings, search hits and file reads each stop at a
configured limit and report truncation, so no single call can dump an unbounded payload
into a context window. Build, dependency and VCS directories (`.git`, `node_modules`,
`build`, `dist`, `target`, …) are pruned from walks.

### A note on `resources/UriTemplateMatcher`

The obvious approach — compiling `{variable}` to `([^/]+)`, as most URI template
libraries do — cannot match anything below the top level: `workspace://files/{path}`
would fail to resolve `workspace://files/src/App.java`. Rather than percent-encoding
separators and making the URIs unreadable, this server's matcher compiles variables to
`(.+?)` so a single variable can span a whole relative path. `UriTemplateMatcherTest`
covers both the nested-path case and the ordinary single-segment case.

### Request validation order

`McpServlet` checks, in order: the `Origin` header (DNS-rebinding protection — rejected
only if present and foreign), JSON parses, basic JSON-RPC shape, `params._meta` declares
a protocol version and capabilities (else `-32602 Invalid params`), the
`MCP-Protocol-Version`/`Mcp-Method`/`Mcp-Name` headers are present and match the body
(else `-32020 HeaderMismatch`), the declared protocol version is one this server supports
(else `-32022 UnsupportedProtocolVersion`, listing what is), and finally the method is
routed (unknown method → `-32601 Method not found`, HTTP 404; unknown tool/resource/
prompt/completion-ref → `-32602 Invalid params`, HTTP 400).

## Security

The server binds to loopback by default and **has no authentication**. Binding to a
routable address exposes the workspace to anything that can reach the port; put an
authenticating proxy in front of it first. Writes are off unless explicitly enabled, and
the sandbox is the only boundary — choose `--root` deliberately. `Origin` header
validation guards against DNS-rebinding from a browser context; it does nothing against a
direct, non-browser client, which is what authentication is for.

## Development

```bash
./gradlew build          # compile + test
./gradlew test           # tests
./gradlew installDist    # runnable distribution under build/install/
```

Tests cover the sandbox boundary (`PathGuardTest`, including symlink escapes), the
filesystem operations and their limits (`WorkspaceServiceTest`), the MCP-facing feature
surface (`CatalogTest`), and URI template matching (`UriTemplateMatcherTest`).
