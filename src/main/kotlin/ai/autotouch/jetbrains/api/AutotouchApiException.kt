package ai.autotouch.jetbrains.api

/**
 * Exception raised when an Autotouch REST API request fails or returns a non-2xx HTTP status.
 */
class AutotouchApiException(
    message: String,
    val statusCode: Int = 0,
    val responseBody: String? = null,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
