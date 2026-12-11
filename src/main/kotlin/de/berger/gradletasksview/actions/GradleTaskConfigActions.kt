package de.berger.gradletasksview.actions

import com.intellij.icons.AllIcons
import com.intellij.ide.actions.RevealFileAction
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.openapi.components.service
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFileManager
import de.berger.gradletasksview.GradleTasksViewBundle
import de.berger.gradletasksview.persistence.GradleTasksViewConfigStore
import de.berger.gradletasksview.ui.GradleTaskViewRefresher
import de.berger.gradletasksview.ui.GradleTasksConfigHelpDialog
import java.io.File

/**
 * Das Zahnrad in der Toolbar ist ein Klappmenue statt eines einzelnen Knopfes (REQ-084):
 * "Configuration" oeffnet wie bisher die `default.yaml`, "Reload" baut die Ansicht mit frisch
 * eingelesener Konfiguration neu auf.
 *
 * Der Reload-Eintrag war der eigentliche Grund fuer das Menue: Eine von Hand geaenderte
 * Konfiguration - vor allem eine neue Icon-Datei - wurde frueher erst wirksam, nachdem das
 * Projekt entladen und neu geladen wurde. Seit REQ-091 geschieht das beim Speichern von selbst;
 * "Reload" bleibt fuer ungespeicherte Editor-Inhalte und fuer Aenderungen, die das Dateisystem
 * der IDE nicht meldet. Beide Eintraege gehoeren zur selben Sache, deshalb teilen sie sich einen
 * Knopf, statt die Toolbar um ein weiteres Symbol zu verbreitern.
 */
class GradleTaskConfigMenuActionGroup : DefaultActionGroup(
    { GradleTasksViewBundle.message("action.configMenu.text") },
    { GradleTasksViewBundle.message("action.configMenu.description") },
    AllIcons.General.Settings,
) {
    init {
        templatePresentation.isPopupGroup = true
        add(GradleTaskOpenDefaultConfigAction())
        add(GradleTaskReloadViewAction())
    }

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT
}

/**
 * Erster Eintrag des Zahnrad-Menues: oeffnet `default.yaml` im Editor (REQ-080).
 *
 * Bewusst die Team-Vorgabe und nicht `custom.yaml`: Letztere schreibt das Plugin selbst und
 * enthaelt nur Abweichungen, die sich beim naechsten Auf- oder Zuklappen ohnehin aendern -
 * von Hand gepflegt wird die Vorgabe. Fehlt die Datei, wird sie mit dem kommentierten
 * Startinhalt angelegt, statt die Aktion ins Leere laufen zu lassen.
 */
class GradleTaskOpenDefaultConfigAction : AnAction(
    { GradleTasksViewBundle.message("action.openDefaultConfig.text") },
    { GradleTasksViewBundle.message("action.openDefaultConfig.description") },
    AllIcons.General.Settings,
) {
    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val file = project.service<GradleTasksViewConfigStore>().ensureDefaultConfigExists() ?: return
        openInEditor(project, file)
    }

    /**
     * Ohne verknuepften Gradle-Build gibt es keinen Ort fuer die Konfiguration (REQ-092) - der
     * Eintrag ist dann ausgegraut, statt eine Datei in einem beliebigen Ordner anzulegen.
     */
    override fun update(e: AnActionEvent) {
        val project = e.project
        e.presentation.isEnabled = project != null &&
            project.service<GradleTasksViewConfigStore>().configDirectory != null
    }

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT
}

/**
 * Zweiter Eintrag des Zahnrad-Menues: speichert noch ungespeicherte Aenderungen an
 * `default.yaml` und `custom.yaml`, liest beide neu ein, wirft die zwischengespeicherten Icons
 * weg und baut die Ansicht neu auf (REQ-084).
 *
 * Gespeicherte Aenderungen und neue Icon-Dateien kommen inzwischen von selbst an (REQ-091).
 * Der Eintrag bleibt fuer zwei Faelle: Text, der im Editor steht, aber noch nicht auf der
 * Platte ist, und Aenderungen, die das Dateisystem der IDE nicht meldet. Fuer den zweiten ist
 * er bewusst ein erzwungenes Neueinlesen und nicht der Zeitstempelvergleich aus
 * `reloadIfChanged()`.
 */
class GradleTaskReloadViewAction : AnAction(
    { GradleTasksViewBundle.message("action.reloadView.text") },
    { GradleTasksViewBundle.message("action.reloadView.description") },
    AllIcons.Actions.Refresh,
) {
    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val store = project.service<GradleTasksViewConfigStore>()
        saveUnsavedEdits(listOfNotNull(store.defaultConfigFile, store.customConfigFile))
        project.service<GradleTaskViewRefresher>().reloadConfigurationAndRefresh()
    }

    /**
     * Schreibt offene Editor-Aenderungen an [files] auf die Platte. Gelesen wird die
     * Konfiguration von dort, nicht aus dem Editor - ohne das Speichern wendete "Reload" den
     * Stand vor der letzten Aenderung an.
     */
    private fun saveUnsavedEdits(files: List<File>) {
        val documentManager = FileDocumentManager.getInstance()
        files.forEach { file ->
            val virtualFile = LocalFileSystem.getInstance().findFileByNioFile(file.toPath()) ?: return@forEach
            val document = documentManager.getCachedDocument(virtualFile) ?: return@forEach
            if (documentManager.isDocumentUnsaved(document)) documentManager.saveDocument(document)
        }
    }

    /**
     * Setzt den Tooltip des Menueeintrags (REQ-084).
     *
     * Das Zahnrad oeffnet ein Listen-Popup (`ActionButton` -> `ActionGroupPopup`), dessen
     * Eintraege ihren Tooltip aus genau diesem Client-Property lesen
     * (`ActionPopupStep.getTooltipTextFor` -> `PopupFactoryImpl.ActionItem.getTooltip`). Die
     * `description` allein reicht dafuer nicht: Sie landet in der Statuszeile, nicht am
     * Mauszeiger. Gesetzt wird hier statt an der `templatePresentation`, weil das Popup mit der
     * frisch aktualisierten Presentation arbeitet.
     */
    override fun update(e: AnActionEvent) {
        e.presentation.putClientProperty(
            ActionUtil.TOOLTIP_TEXT,
            GradleTasksViewBundle.message("action.reloadView.tooltip")
        )
    }

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT
}

/**
 * Info-Knopf rechts daneben: zeigt, wo die Konfiguration liegt und wie sie aufgebaut ist
 * (REQ-080). Die Pfade stammen aus demselben Store, aus dem auch gelesen wird, und sind im
 * Dialog anklickbar.
 */
class GradleTaskShowConfigHelpAction : AnAction(
    { GradleTasksViewBundle.message("action.configHelp.text") },
    { GradleTasksViewBundle.message("action.configHelp.description") },
    AllIcons.General.Information,
) {
    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        GradleTasksConfigHelpDialog(project).show()
    }

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT
}

/**
 * Oeffnet eine Datei im Editor bzw. ein Verzeichnis im Dateimanager. Die Aufloesung laeuft
 * ueber `refreshAndFindFileByNioPath`, weil die Datei gerade erst angelegt worden sein kann
 * und das virtuelle Dateisystem sie sonst noch nicht kennt.
 *
 * Geoeffnet wird ueber `OpenFileDescriptor.navigate`: `FileEditorManager.openFile` ist seit
 * 2026.3 deprecated, und sein Ersatz `requestOpenFile` ist `@ApiStatus.Experimental`.
 */
internal fun openInEditor(project: Project, file: File) {
    if (file.isDirectory) {
        RevealFileAction.openDirectory(file)
        return
    }
    val virtualFile = VirtualFileManager.getInstance().refreshAndFindFileByNioPath(file.toPath()) ?: return
    OpenFileDescriptor(project, virtualFile).navigate(true)
}
