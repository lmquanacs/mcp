package dev.mcp.client.model

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonInclude

/** Self-reported client or server identity: display/logging only, never a security signal. */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
data class Implementation(val name: String?, val title: String?, val version: String?)
