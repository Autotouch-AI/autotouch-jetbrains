package ai.autotouch.jetbrains.settings

import ai.autotouch.jetbrains.api.AutotouchApiClient
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.options.Configurable
import com.intellij.ui.JBColor
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPasswordField
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.FlowLayout
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener

/**
 * Settings page under `Settings | Tools | Autotouch AI`.
 */
class AutotouchSettingsConfigurable : Configurable {

    private var rootPanel: JPanel? = null
    private var apiKeyField: JBPasswordField? = null
    private var baseUrlField: JBTextField? = null
    private var statusLabel: JBLabel? = null
    private var testButton: JButton? = null

    private var loadedApiKey: String = ""
    private var isPopulatingKey: Boolean = false
    private var apiKeyDirty: Boolean = false

    override fun getDisplayName(): String = "Autotouch AI"

    override fun createComponent(): JComponent {
        val keyField = JBPasswordField().apply {
            columns = 40
            emptyText.text = "stk_... (stored in JetBrains PasswordSafe)"
            document.addDocumentListener(object : DocumentListener {
                override fun insertUpdate(e: DocumentEvent) = markKeyDirty()
                override fun removeUpdate(e: DocumentEvent) = markKeyDirty()
                override fun changedUpdate(e: DocumentEvent) = markKeyDirty()
            })
        }
        val urlField = JBTextField(AutotouchApiClient.DEFAULT_BASE_URL, 40)
        val status = JBLabel(" ")
        val button = JButton("Test Connection").apply {
            addActionListener { runConnectionTest() }
        }
        val docsLink = ActionLink("Open API Quickstart") {
            BrowserUtil.browse(AutotouchApiClient.DOCS_URL)
        }
        val mcpLink = ActionLink("Connect via MCP (OAuth)") {
            BrowserUtil.browse(AutotouchApiClient.MCP_DOCS_URL)
        }

        val actionsRow = JPanel(FlowLayout(FlowLayout.LEFT, 8, 0)).apply {
            border = JBUI.Borders.emptyTop(4)
            add(button)
            add(docsLink)
            add(mcpLink)
        }

        val noteLabel = JBLabel(
            "<html>Your Developer API Key is stored securely in JetBrains PasswordSafe.<br>" +
                "Recommended scopes: <code>leads:read</code>, <code>companies:read</code>" +
                " (and <code>leads:write</code> / <code>companies:write</code> to create records).<br>" +
                "Hosted MCP Server URL: <code>${AutotouchApiClient.MCP_SERVER_URL}</code></html>",
        ).apply {
            foreground = JBColor.GRAY
            border = JBUI.Borders.emptyTop(8)
        }

        val form = FormBuilder.createFormBuilder()
            .addLabeledComponent(JBLabel("Developer API Key:"), keyField, 1, false)
            .addLabeledComponent(JBLabel("API Base URL:"), urlField, 1, false)
            .addComponent(actionsRow, 4)
            .addComponent(status, 4)
            .addComponent(noteLabel, 8)
            .addComponentFillVertically(JPanel(), 0)
            .panel

        val container = JPanel(BorderLayout()).apply {
            border = JBUI.Borders.empty(8)
            add(form, BorderLayout.NORTH)
        }

        apiKeyField = keyField
        baseUrlField = urlField
        statusLabel = status
        testButton = button
        rootPanel = container

        reset()
        return container
    }

    private fun markKeyDirty() {
        if (!isPopulatingKey) {
            apiKeyDirty = true
        }
    }

    override fun isModified(): Boolean {
        val settings = AutotouchSettingsState.getInstance()
        val currentUrl = AutotouchApiClient.normalizeBaseUrl(baseUrlField?.text)
        val urlChanged = currentUrl != settings.baseUrl
        val currentKey = apiKeyField?.password?.concatToString()?.trim().orEmpty()
        val keyChanged = apiKeyDirty && currentKey != loadedApiKey
        return urlChanged || keyChanged
    }

    override fun apply() {
        val settings = AutotouchSettingsState.getInstance()
        val normalizedUrl = AutotouchApiClient.normalizeBaseUrl(baseUrlField?.text)
        settings.baseUrl = normalizedUrl
        baseUrlField?.text = normalizedUrl

        if (apiKeyDirty) {
            val newKey = apiKeyField?.password?.concatToString()?.trim().orEmpty()
            loadedApiKey = newKey
            apiKeyDirty = false
            ApplicationManager.getApplication().executeOnPooledThread {
                settings.setApiKey(newKey)
            }
        }
    }

    override fun reset() {
        val settings = AutotouchSettingsState.getInstance()
        baseUrlField?.text = settings.baseUrl
        statusLabel?.text = " "
        apiKeyDirty = false

        ApplicationManager.getApplication().executeOnPooledThread {
            val savedKey = settings.getApiKey().orEmpty()
            ApplicationManager.getApplication().invokeLater({
                val field = apiKeyField ?: return@invokeLater
                if (!apiKeyDirty) {
                    loadedApiKey = savedKey
                    isPopulatingKey = true
                    try {
                        field.text = savedKey
                    } finally {
                        isPopulatingKey = false
                    }
                }
            }, ModalityState.any())
        }
    }

    override fun disposeUIResources() {
        rootPanel = null
        apiKeyField = null
        baseUrlField = null
        statusLabel = null
        testButton = null
    }

    private fun runConnectionTest() {
        val key = apiKeyField?.password?.concatToString()?.trim().orEmpty()
        val url = AutotouchApiClient.normalizeBaseUrl(baseUrlField?.text)
        val status = statusLabel ?: return
        val button = testButton ?: return

        if (key.isEmpty()) {
            status.foreground = JBColor.RED
            status.text = "Enter your Autotouch Developer API Key first."
            return
        }

        button.isEnabled = false
        status.foreground = JBColor.GRAY
        status.text = "Checking connection to $url/auth/check..."

        ApplicationManager.getApplication().executeOnPooledThread {
            val outcome = runCatching {
                AutotouchApiClient(apiKey = key, baseUrl = url).checkAuth()
            }
            ApplicationManager.getApplication().invokeLater({
                val currentStatus = statusLabel ?: return@invokeLater
                val currentButton = testButton ?: return@invokeLater
                currentButton.isEnabled = true
                outcome.onSuccess { result ->
                    currentStatus.foreground = JBColor(0x1E7E34, 0x6AAB73)
                    currentStatus.text = "Connected: ${result.summaryText()}"
                }.onFailure { err ->
                    currentStatus.foreground = JBColor.RED
                    currentStatus.text = "Connection failed: ${err.message ?: err.javaClass.simpleName}"
                }
            }, ModalityState.any())
        }
    }
}
