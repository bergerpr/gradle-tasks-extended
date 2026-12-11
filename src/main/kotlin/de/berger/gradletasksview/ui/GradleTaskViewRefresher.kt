package de.berger.gradletasksview.ui

import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.readAction
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.externalSystem.service.project.manage.ExternalProjectsManager
import com.intellij.openapi.externalSystem.service.project.manage.ProjectDataImportListener
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.SystemInfo
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.openapi.vfs.newvfs.events.VFileMoveEvent
import com.intellij.openapi.vfs.newvfs.events.VFilePropertyChangeEvent
import de.berger.gradletasksview.model.GradleTaskDataProvider
import de.berger.gradletasksview.model.GradleTaskViewMode
import de.berger.gradletasksview.model.expandVirtualTasks
import de.berger.gradletasksview.model.filterHiddenTasks
import de.berger.gradletasksview.model.referenceCandidates
import de.berger.gradletasksview.persistence.GradleTaskViewSettings
import de.berger.gradletasksview.persistence.GradleTasksViewConfigStore
import de.berger.gradletasksview.persistence.classifyConfigDirChange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Orchestriert das Laden, Filtern und Neuaufbauen der Gradle-Task-Ansicht.
 * `Service.Level.PROJECT`: jedes Projektfenster hat eine eigene Instanz und einen
 * eigenen [tree]/State - niemals als Application-Level-Singleton mit
 * projektuebergreifendem State implementieren (siehe REQ-042).
 *
 * Der Konstruktorparameter [cs] wird von der Plattform automatisch mit einem
 * projekt-gebundenen `CoroutineScope` injiziert (Standardmechanismus fuer
 * `@Service`-Klassen seit IntelliJ Platform 2023.3+).
 *
 * Neu aufgebaut wird auf die Ausloeser aus REQ-032. Mit der Debug-Kategorie
 * `#de.berger.gradletasksview` (Help > Diagnostic Tools > Debug Log Settings) schreibt jeder
 * Neuaufbau seinen Anlass und die Zahl der Tasks ins `idea.log`.
 */
@Service(Service.Level.PROJECT)
class GradleTaskViewRefresher(private val project: Project, private val cs: CoroutineScope) {

    private val dataProvider = GradleTaskDataProvider(project)
    private val configStore: GradleTasksViewConfigStore get() = project.service()

    @Volatile private var tree: GradleTasksTree? = null
    @Volatile private var filterText: String = ""

    /**
     * Schuetzt [refreshJob], [configCheckJob] und [pendingIconChange]. Refreshs werden aus
     * mehreren Threads angefordert - Toolbar und Suche auf dem EDT, das Import-Ereignis aus dem
     * Thread des Imports. Ohne Sperre koennten zwei Anforderungen denselben alten Job abbrechen,
     * und einer der beiden neuen liefe unbeaufsichtigt weiter.
     */
    private val lock = Any()
    private var refreshJob: Job? = null
    private var configCheckJob: Job? = null
    private var pendingIconChange = false

    /** Stand der Konfiguration, mit dem der sichtbare Baum zuletzt gebaut wurde (REQ-091). */
    @Volatile private var renderedConfigGeneration = -1L

    /**
     * Zeigt ausgeblendete Knoten ausgegraut mit an, damit sie ueberhaupt wieder einblendbar
     * sind (REQ-078). Reine Ansichtssache und deshalb bewusst **nicht** persistiert: Beim
     * naechsten Start ist der Baum wieder aufgeraeumt.
     */
    @Volatile var showHidden: Boolean = false
        private set

    init {
        // An den Scope des Dienstes gebunden statt an das Projekt: So endet das Abo auch dann,
        // wenn das Plugin bei offenem Projekt entladen wird.
        val connection = project.messageBus.connect(cs)
        connection.subscribe(
            ProjectDataImportListener.TOPIC,
            object : ProjectDataImportListener {
                override fun onImportFinished(projectPath: String?) {
                    scheduleRefresh(debounce = true, reason = "Import abgeschlossen")
                }

                // Der Datenspeicher der IDE haelt die neuen Daten schon, bevor der Import
                // beginnt. Scheitert danach ein Import-Schritt, kommt nur dieses Ereignis - ohne
                // Neuaufbau zeigte die Ansicht dann weiter den alten Stand (ADR-029).
                override fun onImportFailed(projectPath: String?, t: Throwable) {
                    scheduleRefresh(debounce = true, reason = "Import fehlgeschlagen")
                }
            }
        )
        connection.subscribe(
            VirtualFileManager.VFS_CHANGES,
            object : BulkFileListener {
                override fun after(events: List<VFileEvent>) = onFileEvents(events)
            }
        )
        // Das "Daten bereit"-Signal fuer den Projektstart (ADR-029): Die IDE laedt die beim
        // letzten Sync zwischengespeicherten Projektdaten erst in einer eigenen Startaktivitaet,
        // ohne dafuer ein Import-Ereignis zu senden. Bis dahin liefert der Datenprovider eine
        // leere Liste. Ist das schon geschehen, laeuft der Aufruf sofort. Den Dienst holt die
        // Plattform in ihrer eigenen Startaktivitaet unter einer Lesesperre; hier ebenso.
        cs.launch {
            readAction { ExternalProjectsManager.getInstance(project) }.runWhenInitialized {
                scheduleRefresh(debounce = false, reason = "Projektdaten geladen")
            }
        }
    }

    fun attach(tree: GradleTasksTree) {
        this.tree = tree
        tree.onFilterTextChanged = { text -> onFilterTextChanged(text) }
        // Absicherung fuer ein beim Projektstart bereits geoeffnetes (wiederhergestelltes)
        // ToolWindow: der erste Refresh koennte auftreten, bevor der Baum ueberhaupt
        // sichtbar ist.
        tree.onFirstShown = { scheduleRefresh(debounce = false, reason = "erstmals sichtbar") }
        // Liegt dieser Aufruf vor dem Laden der Projektdaten, bleibt der Baum vorerst leer; den
        // Neuaufbau mit Daten loest dann `runWhenInitialized` aus (siehe init).
        scheduleRefresh(debounce = false, reason = "ToolWindow angelegt")
    }

    fun switchMode(mode: GradleTaskViewMode) {
        // Der Wechsel zu Default setzt bewusst KEINE Expand-Abweichungen mehr zurueck:
        // die dateibasierte Expand/Collapse-Konfiguration gilt inzwischen fuer alle
        // Modi (Default/Sort/Nested) gleichermassen, ein automatischer Reset beim
        // Moduswechsel wuerde das direkt wieder zunichtemachen. Zuruecksetzen erfolgt
        // ausschliesslich ueber den expliziten "Reset to Default"-Button/[resetExpandStateToDefault].
        GradleTaskViewSettings.getInstance(project).switchToMode(mode)
        scheduleRefresh(debounce = false, reason = "Moduswechsel")
    }

    /**
     * Schaltet die Modulgliederung um (Feststellbutton, siehe REQ-074). Sie ist orthogonal zu
     * `Sort` und `Nested`: Der Modus bleibt, nur die Modulebene kommt hinzu oder faellt weg. Auf
     * den Inhalt wirkt das nicht - Modul-Excludes greifen unabhaengig davon.
     *
     * In `Default` ist die Modulebene fest (REQ-077); der Feststellbutton ist dort ausgegraut
     * und ruft dies gar nicht erst auf. Der gespeicherte Wert bleibt deshalb erhalten und gilt
     * beim Zurueckwechseln unveraendert weiter.
     */
    fun setShowModules(showModules: Boolean) {
        configStore.setShowModules(showModules)
        scheduleRefresh(debounce = false, reason = "Modulebene")
    }

    /**
     * Schaltet die geerbten Sammelzeilen der Unterprojekte um (REQ-088). Der Zustand liegt in
     * derselben zweistufigen Konfiguration wie die Modulgliederung, weil er dieselbe Art von
     * Entscheidung ist: eine Vorgabe, die ein Team teilen koennen soll.
     */
    fun setShowInheritedTasks(showInheritedTasks: Boolean) {
        configStore.setShowInheritedTasks(showInheritedTasks)
        scheduleRefresh(debounce = false, reason = "geerbte Tasks")
    }

    /** Schaltet die Anzeige ausgeblendeter Knoten um (REQ-078). */
    fun setShowHidden(showHidden: Boolean) {
        this.showHidden = showHidden
        scheduleRefresh(debounce = false, reason = "ausgeblendete Knoten")
    }

    /** Baut die Ansicht neu auf, nachdem sich die Konfiguration geaendert hat. */
    fun requestRefresh() = scheduleRefresh(debounce = false, reason = "angefordert")

    /**
     * Liest die Konfigurationsdateien erzwungenermassen neu ein und baut die Ansicht danach
     * neu auf - der Eintrag "Reload" im Zahnrad-Menue (REQ-084).
     *
     * Gespeicherte Aenderungen und neue Icon-Dateien kommen inzwischen von selbst an (REQ-091).
     * Der Eintrag bleibt fuer alles, was das Dateisystem der IDE nicht meldet, und uebernimmt
     * auch noch ungespeicherte Aenderungen im Editor (siehe `GradleTaskReloadViewAction`).
     */
    fun reloadConfigurationAndRefresh() {
        configStore.forceReload()
        scheduleRefresh(debounce = false, reason = "Reload")
    }

    /** Setzt alle persoenlichen Expand/Collapse-Abweichungen zurueck auf `default.yaml`. */
    fun resetExpandStateToDefault() {
        configStore.resetToDefault()
        scheduleRefresh(debounce = false, reason = "Reset to Default")
    }

    private fun onFilterTextChanged(text: String) {
        filterText = text
        scheduleRefresh(debounce = true, reason = "Filter")
    }

    /**
     * Debounced Rebuild (siehe REQ-031):
     * ein neu gestarteter Refresh bricht einen vorherigen, noch wartenden Refresh ab,
     * statt bei jedem einzelnen Event einen vollstaendigen Rebuild auszuloesen.
     */
    private fun scheduleRefresh(debounce: Boolean, reason: String) {
        synchronized(lock) {
            refreshJob?.cancel()
            refreshJob = cs.launch {
                if (debounce) delay(DEBOUNCE_MILLIS)
                doRefresh(reason)
            }
        }
    }

    /**
     * Baut die Ansicht neu auf, wenn sich im Konfigurationsverzeichnis etwas getan hat (REQ-091).
     *
     * Laeuft auf dem EDT, waehrend das VFS seine Schreibsperre haelt, und sieht jede
     * Dateiaenderung der IDE - deshalb hier nur der reine Pfadvergleich. Eingelesen wird
     * entprellt im Hintergrund.
     */
    private fun onFileEvents(events: List<VFileEvent>) {
        // Ohne verknuepften Gradle-Build gibt es kein Konfigurationsverzeichnis (REQ-092). Der Ort
        // wird je Ereignis neu bestimmt, weil ein Build waehrend der Sitzung hinzukommen kann.
        val configDir = configStore.configDirectory ?: return
        val change = classifyConfigDirChange(
            FileUtil.toSystemIndependentName(configDir.path),
            events.asSequence().flatMap(::pathsOf),
            ignoreCase = !SystemInfo.isFileSystemCaseSensitive,
        )
        if (change.isRelevant) scheduleConfigCheck(iconsChanged = change.icons)
    }

    /**
     * Prueft entprellt, ob eine Dateiaenderung die Ansicht wirklich veraendert (REQ-091).
     *
     * Das Plugin schreibt `custom.yaml` bei jedem Auf- und Zuklappen selbst, und auch diese
     * Ereignisse kommen hier an. Sie duerfen keinen Neuaufbau ausloesen, sonst schaukelte sich
     * das auf: Ein Neuaufbau klappt Knoten auf und schreibt die Datei damit erneut. Neu gebaut
     * wird deshalb nur, wenn der eingelesene Inhalt nicht mehr der ist, mit dem der Baum gebaut
     * wurde, oder wenn sich im `icons/`-Verzeichnis etwas geaendert hat.
     */
    private fun scheduleConfigCheck(iconsChanged: Boolean) {
        synchronized(lock) {
            pendingIconChange = pendingIconChange || iconsChanged
            configCheckJob?.cancel()
            configCheckJob = cs.launch {
                delay(DEBOUNCE_MILLIS)
                val icons = synchronized(lock) { pendingIconChange.also { pendingIconChange = false } }
                val store = configStore
                store.reloadIfChanged()
                if (icons) store.clearIconCache()
                if (icons || store.configGeneration != renderedConfigGeneration) {
                    scheduleRefresh(debounce = false, reason = "Konfiguration geaendert")
                }
            }
        }
    }

    private suspend fun doRefresh(reason: String) {
        val currentTree = tree ?: return
        val settings = GradleTaskViewSettings.getInstance(project)
        val mode = settings.state.selectedMode

        // Die Startfassung von default.yaml entsteht erst hier, also nur, wenn die Ansicht
        // wirklich aufgebaut wird - und nur mit verknuepftem Gradle-Build (REQ-092).
        val store = configStore
        store.ensureStarterConfig()
        // Erlaubt es, default.yaml von Hand zu editieren (z. B. um ein Icon zuzuordnen) und
        // das Ergebnis ohne IDE-Neustart zu sehen. Liest nur dann wirklich neu ein, wenn sich
        // der Zeitstempel einer der beiden Dateien geaendert hat.
        store.reloadIfChanged()
        val configGeneration = store.configGeneration

        // Die geerbten Sammelzeilen fallen hier weg, nicht erst beim Baumaufbau: Sie sind
        // Tasks wie andere auch, nur an einem Modul, das sie nicht selbst definiert (REQ-088).
        val loadedTasks = readAction { dataProvider.loadTasks() }
        val allTasks = if (store.showInheritedTasks()) {
            loadedTasks
        } else {
            loadedTasks.filter { !it.inherited }
        }

        // Die ueber `execute` konfigurierten Knoten entstehen aus der UNGEFILTERTEN Liste
        // (REQ-085): Ein am Originalplatz ausgeblendeter Task soll hier trotzdem erscheinen
        // koennen - genau dafuer gibt es sie.
        val expansion = expandVirtualTasks(allTasks, store.virtualTaskDefinitions())
        // Nur melden, wenn ueberhaupt Tasks da sind: Direkt nach dem Start ist der Datenspeicher
        // der IDE leer, bis sie ihn geladen hat (ADR-029), und dann waere jeder Verweis
        // "unaufgeloest" - eine Warnung, die nichts bedeutet und die echte verdeckt.
        if (allTasks.isNotEmpty()) expansion.unresolved.forEach {
            // Die Kandidatenliste beantwortet gleich die naechste Frage: Gibt es den Task
            // ueberhaupt, und unter welchem Modulpfad kennt die IDE ihn?
            val candidates = referenceCandidates(allTasks, it.execute)
            val whereItIs = if (candidates.isEmpty()) {
                "kein geladener Task traegt diesen Namen"
            } else {
                "vorhanden ist er als ${candidates.joinToString(", ")}"
            }
            LOG.warn("Konfigurierter Knoten '${it.displayName}' in Gruppe '${it.groupPath}' verweist mit " +
                "execute: '${it.execute}' auf keinen vorhandenen Gradle-Task und wird nicht angezeigt - " +
                "$whereItIs (${allTasks.size} Tasks geladen).")
        }
        val allNodes = allTasks + expansion.tasks

        // Reihenfolge ist bedeutsam: Das Ausblenden wirkt VOR der Textsuche, sonst lieferte
        // die Suche Treffer, die im Baum gar nicht existieren (siehe REQ-075).
        val visibleTasks = if (showHidden) {
            allNodes
        } else {
            filterHiddenTasks(allNodes, store.visibilityRules(mode))
        }
        val currentFilter = filterText
        val filtered = if (currentFilter.isBlank()) {
            visibleTasks
        } else {
            // Gegen den qualifizierten Pfad und den Anzeigenamen, passend zum SpeedSearch
            // (siehe GradleTasksSpeedSearch).
            visibleTasks.filter {
                it.taskPath.contains(currentFilter, ignoreCase = true) ||
                    it.displayName.contains(currentFilter, ignoreCase = true)
            }
        }

        val model = GradleTasksTreeModelBuilder.build(mode, filtered, store.showModules())

        withContext(Dispatchers.EDT) {
            val previousSelection = currentTree.stateManager.captureSelectedStableId()
            currentTree.model = model
            currentTree.stateManager.applyPersistedExpansionState()
            currentTree.stateManager.restoreSelection(previousSelection)
            // Defensiv: falls das ToolWindow beim Refresh noch nicht sichtbar/realisiert war
            // (z. B. beim Wiederherstellen eines beim Projektstart bereits geoeffneten
            // ToolWindows), erzwingt dies einen vollstaendigen Re-Layout/Repaint, sobald
            // die Komponente tatsaechlich angezeigt wird.
            currentTree.revalidate()
            currentTree.repaint()
        }
        renderedConfigGeneration = configGeneration

        if (LOG.isDebugEnabled) {
            LOG.debug("Ansicht neu aufgebaut ($reason): ${loadedTasks.size} Tasks geladen, " +
                "${filtered.size} Zeilen nach Ausblenden und Filter, Modus $mode")
        }
    }

    private companion object {
        private val LOG = Logger.getInstance(GradleTaskViewRefresher::class.java)

        const val DEBOUNCE_MILLIS = 300L
    }
}

/** Alle Pfade, die ein Ereignis beruehrt - beim Verschieben und Umbenennen der alte und der neue. */
private fun pathsOf(event: VFileEvent): Sequence<String> = when (event) {
    is VFileMoveEvent -> sequenceOf(event.oldPath, event.newPath)
    is VFilePropertyChangeEvent -> sequenceOf(event.oldPath, event.newPath)
    else -> sequenceOf(event.path)
}
