package dev.mcp.client.model;

import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * One content block of a tool result or prompt message. The specification defines several
 * variants ({@code text}, {@code image}, {@code audio}, {@code resource},
 * {@code resource_link}); rather than modelling each as its own type, the common
 * {@code type}/{@code text} fields are typed and everything else — {@code data},
 * {@code mimeType}, {@code resource}, ... — is captured in {@link #extra()}.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public final class ContentBlock {

	private String type;

	private String text;

	private final Map<String, Object> extra = new LinkedHashMap<>();

	public String type() {
		return type;
	}

	public void setType(String type) {
		this.type = type;
	}

	public String text() {
		return text;
	}

	public void setText(String text) {
		this.text = text;
	}

	@JsonAnyGetter
	public Map<String, Object> extra() {
		return extra;
	}

	@JsonAnySetter
	void putExtra(String key, Object value) {
		extra.put(key, value);
	}

	@Override
	public String toString() {
		return "text".equals(type) ? text : type + extra;
	}

}
