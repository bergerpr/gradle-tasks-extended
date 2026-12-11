---
id: REQ-091
titel: Aenderungen an der Konfiguration wirken ohne Reload
kategorie: persistenz
verifiziert: manuell
betrifft:
  - src/main/kotlin/de/berger/gradletasksview/ui/GradleTaskViewRefresher.kt
  - src/main/kotlin/de/berger/gradletasksview/persistence/ConfigDirChange.kt
  - src/main/kotlin/de/berger/gradletasksview/persistence/GradleTasksViewConfigStore.kt
quelle: Ursachenanalyse "Ansicht aktualisiert sich ab und zu nicht"
---

Wird `default.yaml` oder `custom.yaml` gespeichert oder eine Datei in `icons/` abgelegt oder
entfernt, baut sich die Ansicht von selbst neu auf - ohne "Reload" (REQ-084). Das gilt auch fuer
Aenderungen von aussen, etwa durch `git pull` oder einen Wechsel des Branches, sobald die IDE sie
bemerkt.

Der Refresher hoert dazu auf `VirtualFileManager.VFS_CHANGES` und ordnet die gemeldeten Pfade
dem Konfigurationsverzeichnis des verknuepften Gradle-Builds zu (REQ-092; ohne Build gibt es
keines und damit nichts zu beobachten). Zugeordnet werden (`classifyConfigDirChange`, mit
Unit-Test): eine der beiden YAML-Dateien, das
`icons/`-Verzeichnis oder das Konfigurationsverzeichnis selbst bzw. eines seiner
Elternverzeichnisse (dann beides). Andere Dateien im Verzeichnis zaehlen nicht. Gross- und
Kleinschreibung wird nur ignoriert, wo das Dateisystem sie ignoriert.

Geprueft wird entprellt (300 ms wie in REQ-031) und im Hintergrund: Haben sich die Zeitstempel
geaendert, werden die Dateien neu eingelesen. Neu aufgebaut wird danach nur, wenn sich der
eingelesene **Inhalt** seit dem letzten Neuaufbau geaendert hat (`configGeneration`) oder sich
in `icons/` etwas getan hat; dann wird auch der Icon-Zwischenspeicher geleert. Das ist zwingend:
Das Plugin schreibt `custom.yaml` bei jedem Auf- und Zuklappen selbst, und ein Neuaufbau klappt
Knoten auf. Baute jedes Dateiereignis neu auf, schaukelte sich das auf.

Gelesen wird von der Platte, nicht aus dem Editor. Eine Aenderung wirkt also, sobald die IDE sie
speichert - beim Wechsel in ein anderes Programm, automatisch nach kurzer Untaetigkeit oder mit
Strg+S. "Reload" speichert offene Aenderungen an beiden Dateien vorher selbst.

Nicht abgedeckt sind Aenderungen, die das Dateisystem der IDE nicht meldet, etwa in einem
Verzeichnis, das die IDE nicht beobachtet. Dafuer bleibt "Reload".
