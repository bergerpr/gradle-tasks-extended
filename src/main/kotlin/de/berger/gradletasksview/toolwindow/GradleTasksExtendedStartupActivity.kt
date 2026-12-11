package de.berger.gradletasksview.toolwindow

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.EDT
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import de.berger.gradletasksview.GradleTasksViewBundle
import de.berger.gradletasksview.UpdateRepositoryRegistration
import de.berger.gradletasksview.ui.GradleTaskViewRefresher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Erzeugt [GradleTaskViewRefresher] bereits beim Oeffnen des Projekts (siehe
 * REQ-032, Ausloeser "Projekt wird geoeffnet"),
 * damit der Reimport-Listener auch dann aktiv ist, wenn das ToolWindow noch
 * nicht sichtbar war.
 *
 * Ausserdem traegt sie beim ersten Start das eigene Plugin-Repository in die IDE ein (ADR-030).
 * Das laeuft zwar je Projekt, wirkt aber nur einmal: Der Merker liegt anwendungsweit.
 */
class GradleTasksExtendedStartupActivity : ProjectActivity {
    override suspend fun execute(project: Project) {
        project.service<GradleTaskViewRefresher>()

        val added = withContext(Dispatchers.EDT) { UpdateRepositoryRegistration.registerOnce() } ?: return
        // Eine Einstellung der IDE zu aendern, ohne es zu sagen, waere unhoeflich - die
        // Meldung erscheint genau einmal und nennt den Weg zurueck.
        NotificationGroupManager.getInstance()
            .getNotificationGroup(NOTIFICATION_GROUP_ID)
            .createNotification(
                GradleTasksViewBundle.message("notification.updateRepository.title"),
                GradleTasksViewBundle.message("notification.updateRepository.content", added),
                NotificationType.INFORMATION,
            )
            .notify(project)
    }

    private companion object {
        /** Muss zur `id` der `notificationGroup` in der `plugin.xml` passen. */
        const val NOTIFICATION_GROUP_ID = "Gradle Tasks Extended"
    }
}
