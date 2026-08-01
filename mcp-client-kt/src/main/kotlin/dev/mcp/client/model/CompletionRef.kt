package dev.mcp.client.model

import com.fasterxml.jackson.annotation.JsonInclude

/** What `completion/complete` is completing an argument against: a resource template or a prompt. */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class CompletionRef(val type: String, val uri: String?, val name: String?) {

    companion object {
        fun resource(uriTemplate: String) = CompletionRef("ref/resource", uriTemplate, null)

        fun prompt(promptName: String) = CompletionRef("ref/prompt", null, promptName)
    }

}
