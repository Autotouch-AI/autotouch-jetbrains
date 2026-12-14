package ai.autotouch.jetbrains.actions

import ai.autotouch.jetbrains.toolwindow.AutotouchToolWindowFactory
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.ui.Messages

/**
 * Prompts for a search query and opens the Autotouch AI tool window on the Companies tab.
 */
class SearchCompaniesAction : DumbAwareAction() {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.project != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val query = Messages.showInputDialog(
            project,
            "Enter a company name or domain (leave blank for recent companies):",
            "Search Autotouch Companies",
            null,
        ) ?: return
        AutotouchToolWindowFactory.openAndSearchCompanies(project, query)
    }
}
