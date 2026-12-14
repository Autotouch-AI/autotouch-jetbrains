package ai.autotouch.jetbrains.toolwindow

import ai.autotouch.jetbrains.api.AutotouchApiClient
import ai.autotouch.jetbrains.api.CompanySummary
import ai.autotouch.jetbrains.api.JsonCodec
import ai.autotouch.jetbrains.api.LeadSummary
import ai.autotouch.jetbrains.settings.AutotouchSettingsConfigurable
import ai.autotouch.jetbrains.settings.AutotouchSettingsState
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.ui.JBColor
import com.intellij.ui.JBSplitter
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTabbedPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.components.JBTextField
import com.intellij.ui.content.ContentFactory
import com.intellij.ui.table.JBTable
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.awt.Font
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.ListSelectionModel
import javax.swing.table.DefaultTableModel

/**
 * Tool window factory for the Autotouch AI workspace explorer.
 */
class AutotouchToolWindowFactory : ToolWindowFactory, DumbAware {

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = AutotouchToolWindowPanel(project)
        val content = ContentFactory.getInstance().createContent(panel.rootPanel, "", false)
        content.putUserData(PANEL_KEY, panel)
        toolWindow.contentManager.addContent(content)
    }

    companion object {
        const val TOOL_WINDOW_ID: String = "Autotouch AI"
        private val PANEL_KEY: Key<AutotouchToolWindowPanel> = Key.create("ai.autotouch.jetbrains.toolWindowPanel")

        fun openAndSearchLeads(project: Project, query: String) {
            openPanel(project) { panel ->
                panel.runLeadsSearch(query)
            }
        }

        fun openAndSearchCompanies(project: Project, query: String) {
            openPanel(project) { panel ->
                panel.runCompaniesSearch(query)
            }
        }

        private fun openPanel(project: Project, onReady: (AutotouchToolWindowPanel) -> Unit) {
            val toolWindow = ToolWindowManager.getInstance(project).getToolWindow(TOOL_WINDOW_ID) ?: return
            toolWindow.show {
                val panel = toolWindow.contentManager.contents
                    .firstOrNull()
                    ?.getUserData(PANEL_KEY)
                if (panel != null) {
                    onReady(panel)
                }
            }
        }
    }
}

class AutotouchToolWindowPanel(private val project: Project) {

    val rootPanel: JPanel = JPanel(BorderLayout())

    private val tabbedPane = JBTabbedPane()
    private val statusBar = JBLabel("Configure your API key in Settings | Tools | Autotouch AI.").apply {
        border = JBUI.Borders.empty(4, 8)
        foreground = JBColor.GRAY
    }

    // Leads tab state
    private val leadSearchField = JBTextField().apply {
        emptyText.text = "Search leads by name, email, title, or company..."
        addActionListener { runLeadsSearch(text) }
    }
    private val leadTableModel = readOnlyTableModel(arrayOf("Name", "Title", "Company", "Email", "Status"))
    private val leadTable = JBTable(leadTableModel).apply {
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION)
        emptyText.text = "Run a search to query leads from Autotouch."
    }
    private val leadDetailArea = createDetailArea()
    private var currentLeads: List<LeadSummary> = emptyList()

    // Companies tab state
    private val companySearchField = JBTextField().apply {
        emptyText.text = "Search companies by name or domain..."
        addActionListener { runCompaniesSearch(text) }
    }
    private val qualifiedOnlyCheckbox = JBCheckBox("Qualified only", false)
    private val companyTableModel = readOnlyTableModel(arrayOf("Name", "Domain", "Industry", "Size", "Location"))
    private val companyTable = JBTable(companyTableModel).apply {
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION)
        emptyText.text = "Run a search to query companies from Autotouch."
    }
    private val companyDetailArea = createDetailArea()
    private var currentCompanies: List<CompanySummary> = emptyList()

    // Quick Create Lead inputs
    private val createLeadEmailField = JBTextField(24)
    private val createLeadFirstNameField = JBTextField(24)
    private val createLeadLastNameField = JBTextField(24)
    private val createLeadTitleField = JBTextField(24)
    private val createLeadCompanyField = JBTextField(24)

    // Quick Create Company inputs
    private val createCompanyNameField = JBTextField(24)
    private val createCompanyDomainField = JBTextField(24)
    private val createCompanyIndustryField = JBTextField(24)
    private val createCompanyEmployeeCountField = JBTextField(24)

    private val createOutputArea = createDetailArea()

    init {
        rootPanel.add(buildHeaderToolbar(), BorderLayout.NORTH)

        tabbedPane.addTab("Leads", buildLeadsTab())
        tabbedPane.addTab("Companies", buildCompaniesTab())
        tabbedPane.addTab("Quick Create", buildQuickCreateTab())

        rootPanel.add(tabbedPane, BorderLayout.CENTER)
        rootPanel.add(statusBar, BorderLayout.SOUTH)

        leadTable.selectionModel.addListSelectionListener { e ->
            if (!e.valueIsAdjusting) {
                val idx = leadTable.selectedRow
                val selected = currentLeads.getOrNull(idx)
                leadDetailArea.text = selected?.let { JsonCodec.stringify(it.raw, pretty = true) }.orEmpty()
                leadDetailArea.caretPosition = 0
            }
        }

        companyTable.selectionModel.addListSelectionListener { e ->
            if (!e.valueIsAdjusting) {
                val idx = companyTable.selectedRow
                val selected = currentCompanies.getOrNull(idx)
                companyDetailArea.text = selected?.let { JsonCodec.stringify(it.raw, pretty = true) }.orEmpty()
                companyDetailArea.caretPosition = 0
            }
        }
    }

    private fun buildHeaderToolbar(): JPanel {
        val checkButton = JButton("Check Connection").apply {
            addActionListener { checkConnection() }
        }
        val settingsButton = JButton("Settings").apply {
            addActionListener {
                ShowSettingsUtil.getInstance()
                    .showSettingsDialog(project, AutotouchSettingsConfigurable::class.java)
            }
        }
        val docsButton = JButton("Docs").apply {
            addActionListener { BrowserUtil.browse(AutotouchApiClient.DOCS_URL) }
        }

        return JPanel(FlowLayout(FlowLayout.LEFT, 6, 4)).apply {
            border = JBUI.Borders.empty(4, 4, 0, 4)
            add(checkButton)
            add(settingsButton)
            add(docsButton)
        }
    }

    private fun buildLeadsTab(): JPanel {
        val searchButton = JButton("Search").apply {
            addActionListener { runLeadsSearch(leadSearchField.text) }
        }
        val controls = JPanel(BorderLayout(6, 0)).apply {
            border = JBUI.Borders.empty(6)
            add(leadSearchField, BorderLayout.CENTER)
            add(searchButton, BorderLayout.EAST)
        }

        val split = createVerticalSplitter(JBScrollPane(leadTable), JBScrollPane(leadDetailArea), 0.55f)
        return JPanel(BorderLayout()).apply {
            add(controls, BorderLayout.NORTH)
            add(split, BorderLayout.CENTER)
        }
    }

    private fun buildCompaniesTab(): JPanel {
        val searchButton = JButton("Search").apply {
            addActionListener { runCompaniesSearch(companySearchField.text) }
        }
        val rightControls = JPanel(FlowLayout(FlowLayout.RIGHT, 6, 0)).apply {
            add(qualifiedOnlyCheckbox)
            add(searchButton)
        }
        val controls = JPanel(BorderLayout(6, 0)).apply {
            border = JBUI.Borders.empty(6)
            add(companySearchField, BorderLayout.CENTER)
            add(rightControls, BorderLayout.EAST)
        }

        val split = createVerticalSplitter(JBScrollPane(companyTable), JBScrollPane(companyDetailArea), 0.55f)
        return JPanel(BorderLayout()).apply {
            add(controls, BorderLayout.NORTH)
            add(split, BorderLayout.CENTER)
        }
    }

    private fun buildQuickCreateTab(): JPanel {
        val createLeadButton = JButton("Create Lead").apply {
            addActionListener { submitCreateLead() }
        }
        val createCompanyButton = JButton("Create Company").apply {
            addActionListener { submitCreateCompany() }
        }

        val formsPanel = FormBuilder.createFormBuilder()
            .addComponent(JBLabel("<html><b>Create Lead</b> (<code>POST /leads/</code>)</html>"))
            .addLabeledComponent(JBLabel("Email:"), createLeadEmailField, 1, false)
            .addLabeledComponent(JBLabel("First Name:"), createLeadFirstNameField, 1, false)
            .addLabeledComponent(JBLabel("Last Name:"), createLeadLastNameField, 1, false)
            .addLabeledComponent(JBLabel("Title:"), createLeadTitleField, 1, false)
            .addLabeledComponent(JBLabel("Company:"), createLeadCompanyField, 1, false)
            .addComponent(createLeadButton, 4)
            .addSeparator(12)
            .addComponent(JBLabel("<html><b>Create Company</b> (<code>POST /companies/</code>)</html>"))
            .addLabeledComponent(JBLabel("Name:"), createCompanyNameField, 1, false)
            .addLabeledComponent(JBLabel("Domain:"), createCompanyDomainField, 1, false)
            .addLabeledComponent(JBLabel("Industry:"), createCompanyIndustryField, 1, false)
            .addLabeledComponent(JBLabel("Employee Count:"), createCompanyEmployeeCountField, 1, false)
            .addComponent(createCompanyButton, 4)
            .addComponentFillVertically(JPanel(), 0)
            .panel
            .apply { border = JBUI.Borders.empty(8) }

        val split = createVerticalSplitter(JBScrollPane(formsPanel), JBScrollPane(createOutputArea), 0.65f)
        return JPanel(BorderLayout()).apply {
            add(split, BorderLayout.CENTER)
        }
    }

    private fun createVerticalSplitter(top: JComponent, bottom: JComponent, proportion: Float): JBSplitter =
        JBSplitter(true, proportion).apply {
            firstComponent = top
            secondComponent = bottom
        }

    fun checkConnection() {
        runWithClient("Checking Autotouch connection...") { client ->
            val result = client.checkAuth()
            ApplicationManager.getApplication().invokeLater {
                setStatus("Connected: ${result.summaryText()}", isError = false)
            }
        }
    }

    fun runLeadsSearch(query: String) {
        tabbedPane.selectedIndex = 0
        leadSearchField.text = query
        runWithClient("Searching Autotouch leads...") { client ->
            val result = client.queryLeads(search = query.trim().takeIf { it.isNotEmpty() }, limit = 25)
            ApplicationManager.getApplication().invokeLater {
                currentLeads = result.leads
                leadTableModel.rowCount = 0
                for (lead in result.leads) {
                    leadTableModel.addRow(arrayOf(lead.displayName, lead.title, lead.company, lead.email, lead.status))
                }
                if (result.leads.isNotEmpty()) {
                    leadTable.setRowSelectionInterval(0, 0)
                } else {
                    leadDetailArea.text = ""
                }
                val suffix = if (result.hasMore) " (more available)" else ""
                setStatus("Loaded ${result.leads.size} lead(s)$suffix.", isError = false)
            }
        }
    }

    fun runCompaniesSearch(query: String) {
        tabbedPane.selectedIndex = 1
        companySearchField.text = query
        val qualifiedOnly = qualifiedOnlyCheckbox.isSelected
        runWithClient("Searching Autotouch companies...") { client ->
            val result = client.queryCompanies(
                search = query.trim().takeIf { it.isNotEmpty() },
                limit = 25,
                qualifiedOnly = qualifiedOnly,
            )
            ApplicationManager.getApplication().invokeLater {
                currentCompanies = result.companies
                companyTableModel.rowCount = 0
                for (company in result.companies) {
                    companyTableModel.addRow(
                        arrayOf(company.name, company.domain, company.industry, company.size, company.location),
                    )
                }
                if (result.companies.isNotEmpty()) {
                    companyTable.setRowSelectionInterval(0, 0)
                } else {
                    companyDetailArea.text = ""
                }
                val suffix = if (result.hasMore) " (more available)" else ""
                setStatus("Loaded ${result.companies.size} company record(s)$suffix.", isError = false)
            }
        }
    }

    private fun submitCreateLead() {
        val payload = linkedMapOf<String, Any?>(
            "email" to createLeadEmailField.text.trim(),
            "first_name" to createLeadFirstNameField.text.trim(),
            "last_name" to createLeadLastNameField.text.trim(),
            "title" to createLeadTitleField.text.trim(),
            "company_name" to createLeadCompanyField.text.trim(),
        ).filterValues { it is String && it.isNotBlank() }

        if (payload.isEmpty()) {
            setStatus("Enter at least an email or name to create a lead.", isError = true)
            return
        }

        runWithClient("Creating Autotouch lead...") { client ->
            val created = client.createLead(payload)
            ApplicationManager.getApplication().invokeLater {
                createOutputArea.text = JsonCodec.stringify(created, pretty = true)
                createOutputArea.caretPosition = 0
                setStatus("Lead created.", isError = false)
            }
        }
    }

    private fun submitCreateCompany() {
        val payload = linkedMapOf<String, Any?>(
            "name" to createCompanyNameField.text.trim(),
            "domain" to createCompanyDomainField.text.trim(),
            "industry" to createCompanyIndustryField.text.trim(),
            "employee_count" to createCompanyEmployeeCountField.text.trim(),
        ).filterValues { it is String && it.isNotBlank() }

        if (payload.isEmpty()) {
            setStatus("Enter at least a company name or domain to create a company.", isError = true)
            return
        }

        runWithClient("Creating Autotouch company...") { client ->
            val created = client.createCompany(payload)
            ApplicationManager.getApplication().invokeLater {
                createOutputArea.text = JsonCodec.stringify(created, pretty = true)
                createOutputArea.caretPosition = 0
                setStatus("Company created.", isError = false)
            }
        }
    }

    private fun runWithClient(title: String, block: (AutotouchApiClient) -> Unit) {
        setStatus(title, isError = false)
        ProgressManager.getInstance().run(object : Task.Backgroundable(project, title, true) {
            override fun run(indicator: ProgressIndicator) {
                indicator.isIndeterminate = true
                val client = AutotouchSettingsState.getInstance().createClientOrNull()
                if (client == null) {
                    ApplicationManager.getApplication().invokeLater {
                        setStatus("No API key configured. Open Settings | Tools | Autotouch AI.", isError = true)
                        ShowSettingsUtil.getInstance()
                            .showSettingsDialog(project, AutotouchSettingsConfigurable::class.java)
                    }
                    return
                }
                try {
                    block(client)
                } catch (ex: Exception) {
                    ApplicationManager.getApplication().invokeLater {
                        setStatus("Error: ${ex.message ?: ex.javaClass.simpleName}", isError = true)
                    }
                }
            }
        })
    }

    private fun setStatus(message: String, isError: Boolean) {
        statusBar.foreground = if (isError) JBColor.RED else JBColor.GRAY
        statusBar.text = message
    }

    private fun readOnlyTableModel(columns: Array<String>): DefaultTableModel =
        object : DefaultTableModel(columns, 0) {
            override fun isCellEditable(row: Int, column: Int): Boolean = false
        }

    private fun createDetailArea(): JBTextArea =
        JBTextArea().apply {
            isEditable = false
            lineWrap = false
            font = Font(Font.MONOSPACED, Font.PLAIN, 12)
            border = JBUI.Borders.empty(6)
        }
}
