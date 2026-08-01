package dev.mcp.workspace.resources;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A URI template matcher whose variables may contain {@code /}.
 *
 * <p>
 * The MCP Java SDK's default implementation compiles every {@code {variable}} to
 * {@code ([^/]+)}, which is the right default for REST-style templates but makes
 * {@code workspace://files/{path}} unable to match anything below the top level —
 * {@code workspace://files/src/App.java} simply fails to resolve. Rather than
 * percent-encoding separators into the URIs and making them unreadable, this matcher
 * compiles variables to {@code (.+?)} so a single variable can span a whole relative path.
 */
public final class UriTemplateMatcher {

	private static final Pattern VARIABLE = Pattern.compile("\\{([^/{}]+?)}");

	private final String uriTemplate;

	private final List<String> variableNames = new ArrayList<>();

	private final Pattern pattern;

	public UriTemplateMatcher(String uriTemplate) {
		if (uriTemplate == null || uriTemplate.isBlank()) {
			throw new IllegalArgumentException("uriTemplate must not be empty");
		}
		this.uriTemplate = uriTemplate;

		StringBuilder regex = new StringBuilder("^");
		Matcher matcher = VARIABLE.matcher(uriTemplate);
		int lastEnd = 0;
		while (matcher.find()) {
			regex.append(Pattern.quote(uriTemplate.substring(lastEnd, matcher.start())));
			// Reluctant so that literal text following the variable still anchors it.
			regex.append("(.+?)");
			variableNames.add(matcher.group(1));
			lastEnd = matcher.end();
		}
		regex.append(Pattern.quote(uriTemplate.substring(lastEnd))).append("$");
		this.pattern = Pattern.compile(regex.toString());
	}

	public List<String> variableNames() {
		return List.copyOf(variableNames);
	}

	public Map<String, String> extractVariableValues(String uri) {
		Map<String, String> values = new LinkedHashMap<>();
		if (uri == null) {
			return values;
		}
		Matcher matcher = pattern.matcher(uri);
		if (matcher.matches()) {
			for (int i = 0; i < variableNames.size(); i++) {
				values.put(variableNames.get(i), matcher.group(i + 1));
			}
		}
		return values;
	}

	public boolean matches(String uri) {
		return uri != null && pattern.matcher(uri).matches();
	}

	public static boolean isUriTemplate(String uri) {
		return uri != null && VARIABLE.matcher(uri).find();
	}

	@Override
	public String toString() {
		return "UriTemplateMatcher[" + uriTemplate + "]";
	}

}
