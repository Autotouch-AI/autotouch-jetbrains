package ai.autotouch.jetbrains.actions

import ai.autotouch.jetbrains.api.AutotouchApiClient
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAwareAction

/**
 * Opens the Autotouch Developer API Quickstart documentation in the default browser.
 */
class OpenDocsAction : DumbAwareAction() {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) {
        BrowserUtil.browse(AutotouchApiClient.DOCS_URL)
    }
}
