package dev.mcp.workspace.core;

import dev.mcp.workspace.protocol.LoggingLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What a feature handler is allowed to know about the request it is serving.
 *
 * <p>
 * A stateless server has no session to push notifications on, so diagnostics go to the
 * server's own log rather than back to the client. Keeping that behind an interface means
 * handlers never touch the SDK's transport types, and stay unit-testable without a
 * running server.
 */
public interface FeatureContext {

	void log(LoggingLevel level, String message);

	default void info(String message) {
		log(LoggingLevel.INFO, message);
	}

	default void warn(String message) {
		log(LoggingLevel.WARNING, message);
	}

	/**
	 * The only implementation today. It exists as an interface so handlers depend on this
	 * contract rather than on a logging framework, and so a future session-based binding
	 * can supply one that forwards {@code notifications/message} to the client.
	 */
	static FeatureContext local() {
		return LocalHolder.INSTANCE;
	}

	final class LocalHolder {

		private static final Logger LOG = LoggerFactory.getLogger("workspace");

		private static final FeatureContext INSTANCE = (level, message) -> {
			if (level.level() >= LoggingLevel.ERROR.level()) {
				LOG.error(message);
			}
			else if (level.level() >= LoggingLevel.WARNING.level()) {
				LOG.warn(message);
			}
			else {
				LOG.info(message);
			}
		};

		private LocalHolder() {
		}

	}

}
