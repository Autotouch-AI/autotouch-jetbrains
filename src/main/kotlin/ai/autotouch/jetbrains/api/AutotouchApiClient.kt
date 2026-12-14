package ai.autotouch.jetbrains.api

import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * Pure JDK [HttpClient] client for the Autotouch AI REST API.
 */
class AutotouchApiClient(
    apiKey: String,
    baseUrl: String = DEFAULT_BASE_URL,
    private val timeout: Duration = DEFAULT_TIMEOUT,
    private val httpClient: HttpClient = HttpClient.newBuilder().connectTimeout(timeout).build(),
) {
    private val apiKey: String = apiKey.trim()
    val baseUrl: String = normalizeBaseUrl(baseUrl)

    init {
        require(this.apiKey.isNotEmpty()) { "Autotouch Developer API Key is required." }
        require(this.baseUrl.isNotEmpty()) { "Autotouch API Base URL must not be empty." }
    }

    /**
     * Verifies the Developer API key and returns workspace/scope details via `GET /auth/check`.
     */
    fun checkAuth(): AuthCheckResult {
        val data = request("GET", "/auth/check", null)
        return AuthCheckResult.fromMap(data)
    }

    /**
     * Searches and paginates leads via `POST /leads/query`.
     */
    fun queryLeads(
        search: String? = null,
        limit: Int = 25,
        cursor: String? = null,
    ): LeadQueryResult {
        require(limit in 1..200) { "limit must be between 1 and 200" }
        val pagination = LinkedHashMap<String, Any>()
        pagination["limit"] = limit
        if (!cursor.isNullOrBlank()) {
            pagination["cursor"] = cursor.trim()
        }

        val body = LinkedHashMap<String, Any>()
        body["pagination"] = pagination
        if (!search.isNullOrBlank()) {
            body["search"] = search.trim()
        }

        val data = request("POST", "/leads/query", body)
        val rawLeads = (data["leads"] as? List<*>) ?: emptyList<Any?>()
        val leads = rawLeads.mapNotNull { item ->
            @Suppress("UNCHECKED_CAST")
            (item as? Map<String, Any?>)?.let { LeadSummary.fromMap(it) }
        }
        val hasMore = (data["has_more"] as? Boolean) ?: false
        val nextCursor = stringField(data, "next_cursor")
        return LeadQueryResult(leads = leads, hasMore = hasMore, nextCursor = nextCursor, raw = data)
    }

    /**
     * Searches and paginates companies via `POST /companies/query`.
     */
    fun queryCompanies(
        search: String? = null,
        limit: Int = 25,
        qualifiedOnly: Boolean = false,
        cursor: String? = null,
    ): CompanyQueryResult {
        require(limit in 1..200) { "limit must be between 1 and 200" }
        val body = LinkedHashMap<String, Any>()
        body["qualified_only"] = qualifiedOnly
        body["limit"] = limit
        if (!search.isNullOrBlank()) {
            body["search"] = search.trim()
        }
        if (!cursor.isNullOrBlank()) {
            body["cursor"] = cursor.trim()
        }

        val data = request("POST", "/companies/query", body)
        val rawCompanies = (data["companies"] as? List<*>) ?: emptyList<Any?>()
        val companies = rawCompanies.mapNotNull { item ->
            @Suppress("UNCHECKED_CAST")
            (item as? Map<String, Any?>)?.let { CompanySummary.fromMap(it) }
        }
        val hasMore = (data["has_more"] as? Boolean) ?: false
        val nextCursor = stringField(data, "next_cursor")
        return CompanyQueryResult(companies = companies, hasMore = hasMore, nextCursor = nextCursor, raw = data)
    }

    /**
     * Creates a lead via `POST /leads/`.
     */
    fun createLead(fields: Map<String, Any?>): Map<String, Any?> {
        require(fields.isNotEmpty()) { "Lead fields must not be empty." }
        val cleaned = fields.filterValues { it != null && (it !is String || it.isNotBlank()) }
        require(cleaned.isNotEmpty()) { "Provide at least one non-blank lead field." }
        return request("POST", "/leads/", cleaned)
    }

    /**
     * Creates a company via `POST /companies/`.
     * Converts numeric `employee_count` values to strings to match the Autotouch REST API contract.
     */
    fun createCompany(fields: Map<String, Any?>): Map<String, Any?> {
        require(fields.isNotEmpty()) { "Company fields must not be empty." }
        val payload = LinkedHashMap<String, Any?>()
        for ((key, value) in fields) {
            if (value == null) continue
            if (value is String && value.isBlank()) continue
            if (key == "employee_count" && value is Number) {
                payload[key] = value.toString()
            } else {
                payload[key] = value
            }
        }
        require(payload.isNotEmpty()) { "Provide at least one non-blank company field." }
        return request("POST", "/companies/", payload)
    }

    private fun request(method: String, path: String, body: Map<String, Any?>?): Map<String, Any?> {
        val uri = URI.create("$baseUrl$path")
        val builder = HttpRequest.newBuilder(uri)
            .timeout(timeout)
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)

        if (body != null) {
            val serialized = JsonCodec.stringify(body)
            builder.header("Content-Type", "application/json")
            builder.method(method, HttpRequest.BodyPublishers.ofString(serialized))
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody())
        }

        val response = try {
            httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString())
        } catch (ex: InterruptedException) {
            Thread.currentThread().interrupt()
            throw AutotouchApiException("Request to $path was interrupted.", cause = ex)
        } catch (ex: IOException) {
            throw AutotouchApiException("Network error calling $path: ${ex.message ?: ex.javaClass.simpleName}", cause = ex)
        }

        val responseText = response.body().orEmpty()
        val parsed = parseResponseBody(responseText)

        if (response.statusCode() !in 200..299) {
            val message = extractErrorMessage(response.statusCode(), parsed, responseText)
            throw AutotouchApiException(message, response.statusCode(), responseText)
        }

        return parsed
    }

    private fun parseResponseBody(body: String): Map<String, Any?> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) {
            return emptyMap()
        }
        return try {
            val parsed = JsonCodec.parse(trimmed)
            @Suppress("UNCHECKED_CAST")
            when (parsed) {
                is Map<*, *> -> parsed as Map<String, Any?>
                else -> mapOf("data" to parsed)
            }
        } catch (_: IllegalArgumentException) {
            mapOf("message" to trimmed)
        }
    }

    companion object {
        const val DEFAULT_BASE_URL: String = "https://app.autotouch.ai/api"
        const val MCP_SERVER_URL: String = "https://app.autotouch.ai/api/connected-apps/mcp"
        const val DOCS_URL: String = "https://www.autotouch.ai/docs/api/quickstart"
        const val MCP_DOCS_URL: String = "https://www.autotouch.ai/docs/api/connect-chatgpt-claude"
        const val USER_AGENT: String = "autotouch-jetbrains/0.1.0"
        val DEFAULT_TIMEOUT: Duration = Duration.ofSeconds(30)

        fun normalizeBaseUrl(rawUrl: String?): String {
            val trimmed = rawUrl?.trim().orEmpty()
            val candidate = trimmed.ifEmpty { DEFAULT_BASE_URL }
            return candidate.trimEnd('/')
        }

        internal fun extractErrorMessage(
            statusCode: Int,
            parsed: Map<String, Any?>,
            rawBody: String,
        ): String {
            val detail = parsed["detail"]
            if (detail is List<*> && detail.isNotEmpty()) {
                val joined = detail.mapNotNull { item ->
                    when (item) {
                        is Map<*, *> -> item["msg"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                        else -> item?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                    }
                }.joinToString("; ")
                if (joined.isNotEmpty()) {
                    return joined
                }
            }
            if (detail is String && detail.isNotBlank()) {
                return detail.trim()
            }
            val message = parsed["message"]
            if (message is String && message.isNotBlank()) {
                return message.trim()
            }
            val error = parsed["error"]
            if (error is String && error.isNotBlank()) {
                return error.trim()
            }
            val rawTrimmed = rawBody.trim()
            if (rawTrimmed.isNotEmpty() && rawTrimmed.length <= 240) {
                return rawTrimmed
            }
            return "Autotouch API request failed with HTTP $statusCode"
        }
    }
}
