package dev.mcp.client.model

import com.fasterxml.jackson.annotation.JsonAnyGetter
import com.fasterxml.jackson.annotation.JsonAnySetter
import com.fasterxml.jackson.annotation.JsonIgnoreProperties

/**
 * One content block of a tool result or prompt message. The specification defines several
 * variants (`text`, `image`, `audio`, `resource`, `resource_link`); rather than modelling
 * each as its own type, the common `type`/`text` fields are typed and everything else —
 * `data`, `mimeType`, `resource`, ... — is captured in [extra].
 */
@JsonIgnoreProperties(ignoreUnknown = false)
class ContentBlock {

    var type: String? = null

    var text: String? = null

    private val extraProps: MutableMap<String, Any?> = LinkedHashMap()

    @get:JsonAnyGetter
    val extra: Map<String, Any?>
        get() = extraProps

    @JsonAnySetter
    fun putExtra(key: String, value: Any?) {
        extraProps[key] = value
    }

    override fun toString(): String = if (type == "text") text ?: "" else "$type$extraProps"

}
