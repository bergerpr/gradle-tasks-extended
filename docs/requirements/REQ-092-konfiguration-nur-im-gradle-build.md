---
id: REQ-092
titel: Konfiguration entsteht nur in Gradle-Builds, in deren Wurzelverzeichnis
kategorie: persistenz
verifiziert: manuell
betrifft:
  - src/main/kotlin/de/berger/gradletasksview/persistence/ConfigLocation.kt
  - src/main/kotlin/de/berger/gradletasksview/persistence/GradleTasksViewConfigStore.kt
  - src/main/kotlin/de/berger/gradletasksview/ui/GradleTaskViewRefresher.kt
  - src/main/kotlin/de/berger/gradletasksview/actions/GradleTaskConfigActions.kt
  - src/main/kotlin/de/berger/gradletasksview/ui/GradleTasksConfigHelpDialog.kt
quelle: Wunsch des Benutzers, 2026-12-10
---

Die Konfiguration (`gradle/gradle_tasks_extended/` mit `default.yaml`, `custom.yaml` und
`icons/`) liegt im Wurzelverzeichnis des mit der IDE verknuepften Gradle-Builds - nicht
zwingend im geoeffneten Ordner. Ohne verknuepften Build legt das Plugin weder Ordner noch Datei
an, liest nichts und schreibt nichts. "Configuration" im Zahnrad-Menue ist dann ausgegraut, und
die Hilfe zeigt statt der Pfade einen Hinweis.

Welcher Build gilt, entscheidet `chooseConfigRoot` (mit Unit-Test):

- ein Build im geoeffneten Ordner selbst - der Normalfall;
- sonst der naechstgelegene: zuerst Builds innerhalb des Ordners, dann der mit den wenigsten
  Pfadsegmenten, bei Gleichstand der alphabetisch erste. Die Wahl haengt damit nicht von der
  Reihenfolge ab, in der die IDE mehrere Builds liefert.

Die verknuepften Builds kommen aus den Einstellungen der Gradle-Integration
(`ExternalSystemApiUtil.getSettings(project, GradleConstants.SYSTEM_ID).linkedProjectsSettings`)
und stehen damit schon beim Projektstart fest, bevor Projektdaten geladen sind. Der Ort wird bei
jedem Zugriff neu bestimmt: Wird waehrend der Sitzung ein Build verknuepft oder entfernt, liest
der naechste Abgleich vom neuen Ort.

Die Startfassung von `default.yaml` (REQ-070) entsteht erst, wenn die Ansicht mit einem
verknuepften Build aufgebaut wird, und zwar einmal je Sitzung und Ort. Frueher legte sie schon
das Anlegen des Konfigurationsdienstes an - in jedem Projekt, in dem das ToolWindow einmal
sichtbar war, auch ohne Gradle, und immer im geoeffneten Ordner.

Liegt der Build in einem Unterordner, zeigt die Ansicht seine Tasks wie sonst auch: Sie liest die
importierten Projektdaten aller verknuepften Builds (REQ-020), egal wo der geoeffnete Ordner
liegt, und Gradle selbst laeuft im Verzeichnis des Builds. Voraussetzung ist nur, dass die IDE den
Build verknuepft hat, etwa ueber "Load Gradle Project".
