package dev.mcp.workspace.protocol;

/** The eight syslog-derived severities used by {@code io.modelcontextprotocol/logLevel}. */
public enum LoggingLevel {

	DEBUG, INFO, NOTICE, WARNING, ERROR, CRITICAL, ALERT, EMERGENCY;

	/** Higher is more severe, so callers can compare against a configured threshold. */
	public int level() {
		return ordinal();
	}

}
