package dev.mcp.workspace.protocol;

/** Self-reported client or server identity: display/logging only, never a security signal. */
public record Implementation(String name, String title, String version) {
}
