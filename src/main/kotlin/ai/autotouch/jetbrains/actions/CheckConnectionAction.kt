package ai.autotouch.jetbrains.actions

import ai.autotouch.jetbrains.settings.AutotouchSettingsConfigurable
import ai.autotouch.jetbrains.settings.AutotouchSettingsState
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.DumbAwareAction

/**
 * Verifies the configured Autotouch Developer API key via `GET /auth/check`.
 */
class CheckConnectionAction : DumbAwareAction() {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project
        ProgressManager.getInstance().run(object : Task.Backgroundable(project, "Checking Autotouch Connection", true) {
            override fun run(indicator: ProgressIndicator) {
                indicator.isIndeterminate = true
                val client = AutotouchSettingsState.getInstance().createClientOrNull()
                if (client == null) {
                    ApplicationManager.getApplication().invokeLater {
                        notify(
                            project,
                            "Autotouch API key not configured",
                            "Add your Developer API Key under Settings | Tools | Autotouch AI.",
                            NotificationType.WARNING,
                        )
                        ShowSettingsUtil.getInstance()
                            .showSettingsDialog(project, AutotouchSettingsConfigurable::class.java)
                    }
                    return
                }

                try {
                    val result = client.checkAuth()
                    ApplicationManager.getApplication().invokeLater {
                        notify(
                            project,
                            "Autotouch AI Connected",
                            result.summaryText(),
                            NotificationType.INFORMATION,
                        )
                    }
                } catch (ex: Exception) {
                    ApplicationManager.getApplication().invokeLater {
                        notify(
                            project,
                            "Autotouch Connection Failed",
                            ex.message ?: ex.javaClass.simpleName,
                            NotificationType.ERROR,
                        )
                    }
                }
            }
        })
    }

    private fun notify(
        project: com.intellij.openapi.project.Project?,
        title: String,
        content: String,
        type: NotificationType,
    ) {
        NotificationGroupManager.getInstance()
            .getNotificationGroup("Autotouch AI")
            .createNotification(title, content, type)
            .notify(project)
    }
}
