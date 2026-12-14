package ai.autotouch.jetbrains.api

data class AuthCheckResult(
    val authenticated: Boolean,
    val userEmail: String?,
    val organizationName: String?,
    val organizationId: String?,
    val scopes: List<String>,
    val raw: Map<String, Any?>,
) {
    fun summaryText(): String {
        val parts = mutableListOf<String>()
        if (!organizationName.isNullOrBlank()) {
            parts.add("Workspace: $organizationName")
        } else if (!organizationId.isNullOrBlank()) {
            parts.add("Org ID: $organizationId")
        }
        if (!userEmail.isNullOrBlank()) {
            parts.add("User: $userEmail")
        }
        if (scopes.isNotEmpty()) {
            parts.add("Scopes: ${scopes.joinToString(", ")}")
        }
        return if (parts.isEmpty()) "Authenticated with Autotouch AI" else parts.joinToString(" | ")
    }

    companion object {
        fun fromMap(map: Map<String, Any?>): AuthCheckResult {
            val userMap = map["user"] as? Map<*, *>
            val orgMap = (map["organization"] ?: map["org"]) as? Map<*, *>

            val email = stringField(map, "email")
                ?: stringField(map, "user_email")
                ?: userMap?.let { stringField(it, "email") }

            val orgName = stringField(map, "organization_name")
                ?: stringField(map, "org_name")
                ?: orgMap?.let { stringField(it, "name") }

            val orgId = stringField(map, "organization_id")
                ?: stringField(map, "org_id")
                ?: orgMap?.let { stringField(it, "id") }

            val rawScopes = (map["scopes"] ?: map["granted_scopes"]) as? List<*>
            val scopes = rawScopes?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) } ?: emptyList()

            val authenticated = (map["authenticated"] as? Boolean)
                ?: (map["ok"] as? Boolean)
                ?: true

            return AuthCheckResult(
                authenticated = authenticated,
                userEmail = email,
                organizationName = orgName,
                organizationId = orgId,
                scopes = scopes,
                raw = map,
            )
        }
    }
}

data class LeadSummary(
    val id: String,
    val displayName: String,
    val title: String,
    val company: String,
    val email: String,
    val status: String,
    val raw: Map<String, Any?>,
) {
    companion object {
        fun fromMap(map: Map<String, Any?>): LeadSummary {
            val id = stringField(map, "id") ?: stringField(map, "_id") ?: ""
            val firstName = stringField(map, "first_name").orEmpty()
            val lastName = stringField(map, "last_name").orEmpty()
            val fullName = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
            val email = stringField(map, "email").orEmpty()
            val displayName = fullName.ifBlank { email.ifBlank { id.ifBlank { "Unnamed Lead" } } }
            val title = stringField(map, "title").orEmpty()
            val company = stringField(map, "company_name")
                ?: stringField(map, "company_domain")
                ?: ""
            val status = stringField(map, "lead_status")
                ?: stringField(map, "status")
                ?: ""

            return LeadSummary(
                id = id,
                displayName = displayName,
                title = title,
                company = company,
                email = email,
                status = status,
                raw = map,
            )
        }
    }
}

data class LeadQueryResult(
    val leads: List<LeadSummary>,
    val hasMore: Boolean,
    val nextCursor: String?,
    val raw: Map<String, Any?>,
)

data class CompanySummary(
    val id: String,
    val name: String,
    val domain: String,
    val industry: String,
    val size: String,
    val location: String,
    val raw: Map<String, Any?>,
) {
    companion object {
        fun fromMap(map: Map<String, Any?>): CompanySummary {
            val id = stringField(map, "id") ?: stringField(map, "_id") ?: ""
            val domain = stringField(map, "domain").orEmpty()
            val name = stringField(map, "name") ?: domain.ifBlank { id.ifBlank { "Unnamed Company" } }
            val industry = stringField(map, "industry").orEmpty()
            val size = stringField(map, "company_size")
                ?: stringField(map, "employee_count")
                ?: ""
            val location = listOfNotNull(
                stringField(map, "city"),
                stringField(map, "state"),
                stringField(map, "country"),
            ).filter { it.isNotBlank() }.joinToString(", ")

            return CompanySummary(
                id = id,
                name = name,
                domain = domain,
                industry = industry,
                size = size,
                location = location,
                raw = map,
            )
        }
    }
}

data class CompanyQueryResult(
    val companies: List<CompanySummary>,
    val hasMore: Boolean,
    val nextCursor: String?,
    val raw: Map<String, Any?>,
)

internal fun stringField(map: Map<*, *>, key: String): String? {
    val value = map[key] ?: return null
    val str = value.toString().trim()
    return str.takeIf { it.isNotEmpty() }
}
