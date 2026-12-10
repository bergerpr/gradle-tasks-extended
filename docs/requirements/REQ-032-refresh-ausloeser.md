---
id: REQ-032
titel: Refresh-Ausloeser
kategorie: plattform
verifiziert: manuell
betrifft:
  - src/main/kotlin/de/berger/gradletasksview/ui/GradleTaskViewRefresher.kt
  - src/main/kotlin/de/berger/gradletasksview/toolwindow/GradleTasksExtendedStartupActivity.kt
  - src/main/kotlin/de/berger/gradletasksview/ui/GradleTasksTree.kt
quelle: Plan.md, Abschnitt "Refresh-Strategie / Trigger"
---

Die Ansicht baut sich neu auf bei:

- einem abgeschlossenen Gradle-Import (`ProjectDataImportListener.onImportFinished`) und
  ebenso bei einem gescheiterten (`onImportFailed`) - der Datenspeicher der IDE haelt die neuen
  Daten dann schon (ADR-029);
- dem Laden der zwischengespeicherten Projektdaten beim Projektstart
  (`ExternalProjectsManager.runWhenInitialized`, ADR-029);
- einer Aenderung im Konfigurationsverzeichnis (REQ-091);
- einer Aenderung des Filtertexts, einem Moduswechsel, den Schaltern der Toolbar, "Reload" und
  "Reset to Default";
- dem Anlegen des ToolWindows und seinem erstmaligen Sichtbarwerden.

Der Dienst entsteht schon beim Projektstart (`postStartupActivity`, ADR-010), damit er diese
Ereignisse auch dann empfaengt, wenn das ToolWindow noch nie geoeffnet war.

Beim Projektstart gibt es fuer die Daten genau einen verlaesslichen Zeitpunkt: Die IDE laedt den
beim letzten Sync zwischengespeicherten Stand in einer eigenen Startaktivitaet und sendet dabei
kein Import-Ereignis; bis dahin ist die Liste leer. Ein frueh angelegtes ToolWindow zeigt also
zunaechst nichts und fuellt sich, sobald `runWhenInitialized` feuert.
