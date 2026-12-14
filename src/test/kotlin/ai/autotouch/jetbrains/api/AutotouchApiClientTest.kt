package ai.autotouch.jetbrains.api

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.CopyOnWriteArrayList

class AutotouchApiClientTest {

    private data class RecordedRequest(
        val method: String,
        val path: String,
        val authHeader: String?,
        val acceptHeader: String?,
        val contentTypeHeader: String?,
        val body: String,
    )

    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val requests = CopyOnWriteArrayList<RecordedRequest>()
    private var nextStatus: Int = 200
    private var nextResponseBody: String = "{}"

    @Before
    fun setUp() {
        requests.clear()
        nextStatus = 200
        nextResponseBody = "{}"

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api") { exchange ->
            handleExchange(exchange)
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}/api"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun handleExchange(exchange: HttpExchange) {
        val bodyBytes = exchange.requestBody.readAllBytes()
        val bodyText = String(bodyBytes, StandardCharsets.UTF_8)
        requests.add(
            RecordedRequest(
                method = exchange.requestMethod,
                path = exchange.requestURI.rawPath,
                authHeader = exchange.requestHeaders.getFirst("Authorization"),
                acceptHeader = exchange.requestHeaders.getFirst("Accept"),
                contentTypeHeader = exchange.requestHeaders.getFirst("Content-Type"),
                body = bodyText,
            ),
        )

        val responseBytes = nextResponseBody.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(nextStatus, responseBytes.size.toLong())
        exchange.responseBody.use { it.write(responseBytes) }
    }

    @Test
    fun `checkAuth calls GET auth check with bearer header and parses scopes`() {
        nextResponseBody = """
            {
              "authenticated": true,
              "user": {"email": "alex@acme.io"},
              "organization": {"id": "org_123", "name": "Acme Sales"},
              "scopes": ["leads:read", "companies:read"]
            }
        """.trimIndent()

        val client = AutotouchApiClient(apiKey = "stk_test_key", baseUrl = "$baseUrl///")
        val result = client.checkAuth()

        assertTrue(result.authenticated)
        assertEquals("alex@acme.io", result.userEmail)
        assertEquals("Acme Sales", result.organizationName)
        assertEquals("org_123", result.organizationId)
        assertEquals(listOf("leads:read", "companies:read"), result.scopes)
        assertTrue(result.summaryText().contains("Acme Sales"))
        assertTrue(result.summaryText().contains("leads:read"))

        assertEquals(1, requests.size)
        val req = requests.first()
        assertEquals("GET", req.method)
        assertEquals("/api/auth/check", req.path)
        assertEquals("Bearer stk_test_key", req.authHeader)
        assertEquals("application/json", req.acceptHeader)
    }

    @Test
    fun `queryLeads sends POST leads query and maps lead summaries`() {
        nextResponseBody = """
            {
              "leads": [
                {
                  "id": "lead_1",
                  "first_name": "Jordan",
                  "last_name": "Lee",
                  "title": "VP Sales",
                  "company_name": "Northwind",
                  "email": "jordan@northwind.io",
                  "lead_status": "contacted"
                }
              ],
              "has_more": true,
              "next_cursor": "cur_abc"
            }
        """.trimIndent()

        val client = AutotouchApiClient(apiKey = "stk_test_key", baseUrl = baseUrl)
        val result = client.queryLeads(search = "jordan", limit = 15, cursor = "cur_prev")

        assertEquals(1, result.leads.size)
        assertTrue(result.hasMore)
        assertEquals("cur_abc", result.nextCursor)

        val lead = result.leads.first()
        assertEquals("lead_1", lead.id)
        assertEquals("Jordan Lee", lead.displayName)
        assertEquals("VP Sales", lead.title)
        assertEquals("Northwind", lead.company)
        assertEquals("jordan@northwind.io", lead.email)
        assertEquals("contacted", lead.status)

        val req = requests.first()
        assertEquals("POST", req.method)
        assertEquals("/api/leads/query", req.path)
        assertEquals("application/json", req.contentTypeHeader)

        val sent = JsonCodec.parseObject(req.body)
        assertEquals("jordan", sent["search"])
        @Suppress("UNCHECKED_CAST")
        val pagination = sent["pagination"] as Map<String, Any?>
        assertEquals(15L, pagination["limit"])
        assertEquals("cur_prev", pagination["cursor"])
    }

    @Test
    fun `queryCompanies sends POST companies query and maps company summaries`() {
        nextResponseBody = """
            {
              "companies": [
                {
                  "id": "comp_1",
                  "name": "Northwind",
                  "domain": "northwind.io",
                  "industry": "B2B Software",
                  "company_size": "51-200",
                  "city": "Austin",
                  "state": "TX",
                  "country": "US"
                }
              ],
              "has_more": false,
              "next_cursor": null
            }
        """.trimIndent()

        val client = AutotouchApiClient(apiKey = "stk_test_key", baseUrl = baseUrl)
        val result = client.queryCompanies(search = "northwind", limit = 10, qualifiedOnly = true)

        assertEquals(1, result.companies.size)
        assertFalse(result.hasMore)
        assertNull(result.nextCursor)

        val company = result.companies.first()
        assertEquals("comp_1", company.id)
        assertEquals("Northwind", company.name)
        assertEquals("northwind.io", company.domain)
        assertEquals("B2B Software", company.industry)
        assertEquals("51-200", company.size)
        assertEquals("Austin, TX, US", company.location)

        val req = requests.first()
        assertEquals("POST", req.method)
        assertEquals("/api/companies/query", req.path)
        assertEquals("application/json", req.contentTypeHeader)

        val sent = JsonCodec.parseObject(req.body)
        assertEquals(true, sent["qualified_only"])
        assertEquals(10L, sent["limit"])
        assertEquals("northwind", sent["search"])
    }

    @Test
    fun `createLead posts to trailing slash leads endpoint`() {
        nextStatus = 201
        nextResponseBody = """{"id": "lead_new", "email": "maya@example.com", "first_name": "Maya"}"""

        val client = AutotouchApiClient(apiKey = "stk_test_key", baseUrl = baseUrl)
        val created = client.createLead(
            mapOf(
                "email" to "maya@example.com",
                "first_name" to "Maya",
                "last_name" to "   ",
            ),
        )

        assertEquals("lead_new", created["id"])
        val req = requests.first()
        assertEquals("POST", req.method)
        assertEquals("/api/leads/", req.path)
        val sent = JsonCodec.parseObject(req.body)
        assertEquals("maya@example.com", sent["email"])
        assertEquals("Maya", sent["first_name"])
        assertFalse(sent.containsKey("last_name"))
    }

    @Test
    fun `createCompany posts to companies endpoint and coerces numeric employee_count to string`() {
        nextStatus = 201
        nextResponseBody = """{"id": "comp_new", "name": "Example Corp", "domain": "example.com"}"""

        val client = AutotouchApiClient(apiKey = "stk_test_key", baseUrl = baseUrl)
        val created = client.createCompany(
            mapOf(
                "name" to "Example Corp",
                "domain" to "example.com",
                "employee_count" to 120,
            ),
        )

        assertEquals("comp_new", created["id"])
        val req = requests.first()
        assertEquals("POST", req.method)
        assertEquals("/api/companies/", req.path)
        val sent = JsonCodec.parseObject(req.body)
        assertEquals("120", sent["employee_count"])
    }

    @Test
    fun `raises AutotouchApiException on 401 string detail`() {
        nextStatus = 401
        nextResponseBody = """{"detail": "Invalid API key"}"""

        val client = AutotouchApiClient(apiKey = "stk_bad", baseUrl = baseUrl)
        try {
            client.checkAuth()
            fail("Expected AutotouchApiException")
        } catch (ex: AutotouchApiException) {
            assertEquals(401, ex.statusCode)
            assertEquals("Invalid API key", ex.message)
        }
    }

    @Test
    fun `raises AutotouchApiException on 422 FastAPI validation list detail`() {
        nextStatus = 422
        nextResponseBody = """{"detail": [{"msg": "email is invalid"}, {"msg": "domain required"}]}"""

        val client = AutotouchApiClient(apiKey = "stk_test_key", baseUrl = baseUrl)
        try {
            client.createLead(mapOf("email" to "not-an-email"))
            fail("Expected AutotouchApiException")
        } catch (ex: AutotouchApiException) {
            assertEquals(422, ex.statusCode)
            assertEquals("email is invalid; domain required", ex.message)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects blank api key`() {
        AutotouchApiClient(apiKey = "   ", baseUrl = baseUrl)
    }

    @Test
    fun `normalizeBaseUrl defaults and strips trailing slashes`() {
        assertEquals(AutotouchApiClient.DEFAULT_BASE_URL, AutotouchApiClient.normalizeBaseUrl(null))
        assertEquals(AutotouchApiClient.DEFAULT_BASE_URL, AutotouchApiClient.normalizeBaseUrl("   "))
        assertEquals("https://app.autotouch.ai/api", AutotouchApiClient.normalizeBaseUrl("https://app.autotouch.ai/api///"))
    }
}
