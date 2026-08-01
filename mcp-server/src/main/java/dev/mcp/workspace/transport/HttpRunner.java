package dev.mcp.workspace.transport;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.mcp.workspace.config.ServerConfig;
import dev.mcp.workspace.core.FeatureCatalog;
import org.eclipse.jetty.ee11.servlet.ServletContextHandler;
import org.eclipse.jetty.ee11.servlet.ServletHolder;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Streamable HTTP binding for MCP {@value ServerIdentity#PROTOCOL_VERSION}: every request
 * is self-contained (protocol version and capabilities travel in the request itself, not a
 * session), so any instance behind a load balancer can serve any request. Jetty hosts a
 * single hand-rolled servlet, {@link McpServlet}, since the MCP Java SDK does not yet
 * implement this protocol revision.
 */
public final class HttpRunner {

	private static final Logger LOG = LoggerFactory.getLogger(HttpRunner.class);

	private HttpRunner() {
	}

	public static void run(ServerConfig config, FeatureCatalog catalog, ObjectMapper json) throws Exception {
		McpServlet servlet = new McpServlet(catalog, json, config);

		Server jetty = new Server();
		ServerConnector connector = new ServerConnector(jetty);
		connector.setHost(config.httpHost());
		connector.setPort(config.httpPort());
		jetty.addConnector(connector);

		ServletContextHandler context = new ServletContextHandler(ServletContextHandler.NO_SESSIONS);
		context.setContextPath("/");
		context.addServlet(new ServletHolder(servlet), config.httpEndpoint());
		jetty.setHandler(context);

		Runtime.getRuntime().addShutdownHook(new Thread(() -> {
			try {
				jetty.stop();
			}
			catch (Exception e) {
				LOG.warn("Shutdown did not complete cleanly: {}", e.toString());
			}
		}, "mcp-http-shutdown"));

		jetty.start();
		LOG.info("MCP Streamable HTTP server (protocol {}) listening on http://{}:{}{} (root={}, writes={})",
				ServerIdentity.PROTOCOL_VERSION, config.httpHost(), config.httpPort(), config.httpEndpoint(),
				config.root(), config.allowWrite() ? "enabled" : "disabled");
		jetty.join();
	}

}
