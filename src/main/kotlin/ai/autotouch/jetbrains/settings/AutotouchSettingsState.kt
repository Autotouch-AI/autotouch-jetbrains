package ai.autotouch.jetbrains.settings

import ai.autotouch.jetbrains.api.AutotouchApiClient
import com.intellij.credentialStore.CredentialAttributes
import com.intellij.credentialStore.Credentials
import com.intellij.credentialStore.generateServiceName
import com.intellij.ide.passwordSafe.PasswordSafe
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

/**
 * Application-level settings for the Autotouch AI plugin.
 * Non-sensitive settings (API base URL) are persisted in XML;
 * the Developer API Key is stored exclusively in JetBrains [PasswordSafe].
 */
@Service(Service.Level.APP)
@State(
    name = "AutotouchSettingsState",
    storages = [Storage("autotouch-ai.xml")],
)
class AutotouchSettingsState : PersistentStateComponent<AutotouchSettingsState.State> {

    data class State(
        var baseUrl: String = AutotouchApiClient.DEFAULT_BASE_URL,
    )

    private var state = State()

    override fun getState(): State = state

    override fun loadState(state: State) {
        this.state = State(
            baseUrl = AutotouchApiClient.normalizeBaseUrl(state.baseUrl),
        )
    }

    var baseUrl: String
        get() = AutotouchApiClient.normalizeBaseUrl(state.baseUrl)
        set(value) {
            state.baseUrl = AutotouchApiClient.normalizeBaseUrl(value)
        }

    /**
     * Reads the Developer API Key from JetBrains [PasswordSafe].
     * Call from a background thread when possible to avoid blocking the EDT on OS keychains.
     */
    fun getApiKey(): String? {
        val password = PasswordSafe.instance.getPassword(credentialAttributes())
        return password?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Saves or clears the Developer API Key in JetBrains [PasswordSafe].
     */
    fun setApiKey(apiKey: String?) {
        val normalized = apiKey?.trim().orEmpty()
        val credentials = if (normalized.isEmpty()) {
            null
        } else {
            Credentials(CREDENTIAL_USER, normalized)
        }
        PasswordSafe.instance.set(credentialAttributes(), credentials)
    }

    /**
     * Builds a configured [AutotouchApiClient] from the stored credentials, or returns null if no API key is saved.
     * Call from a background thread.
     */
    fun createClientOrNull(): AutotouchApiClient? {
        val key = getApiKey() ?: return null
        return AutotouchApiClient(apiKey = key, baseUrl = baseUrl)
    }

    companion object {
        private const val CREDENTIAL_SUBSYSTEM = "AutotouchAI"
        private const val CREDENTIAL_KEY = "DeveloperApiKey"
        private const val CREDENTIAL_USER = "autotouch-api-key"

        fun getInstance(): AutotouchSettingsState =
            ApplicationManager.getApplication().getService(AutotouchSettingsState::class.java)

        private fun credentialAttributes(): CredentialAttributes =
            CredentialAttributes(generateServiceName(CREDENTIAL_SUBSYSTEM, CREDENTIAL_KEY))
    }
}
