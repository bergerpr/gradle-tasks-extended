---
id: REQ-084
titel: Zahnrad als Klappmenue mit Konfiguration und Reload
kategorie: interaktion
verifiziert: konstruktiv
betrifft:
  - src/main/kotlin/de/berger/gradletasksview/actions/GradleTaskConfigActions.kt
  - src/main/kotlin/de/berger/gradletasksview/toolwindow/GradleTasksExtendedPanel.kt
  - src/main/kotlin/de/berger/gradletasksview/ui/GradleTaskViewRefresher.kt
  - src/main/kotlin/de/berger/gradletasksview/persistence/GradleTasksViewConfigStore.kt
  - src/main/resources/messages/GradleTasksViewBundle.properties
quelle: Wunsch des Benutzers
---

Das Zahnrad in der Toolbar (REQ-080) ist ein Klappmenue mit zwei Eintraegen:

- **Configuration** - oeffnet wie bisher die `default.yaml` des Projekts im Editor und legt sie
  vorher an, falls sie fehlt.
- **Reload** - speichert offene Editor-Aenderungen an `default.yaml` und `custom.yaml`, liest
  beide und das Icon-Verzeichnis neu ein und baut die Ansicht damit neu auf.

`Reload` war der Grund fuer das Menue: Neue Icons und geaenderte Konfiguration wurden anfangs
erst wirksam, nachdem das Projekt entladen und neu geladen wurde. Gespeicherte Aenderungen
kommen inzwischen von selbst an (REQ-091); `Reload` bleibt fuer die Faelle, die das nicht
abdeckt (siehe unten). Beide Eintraege gehoeren zur selben Sache und teilen sich deshalb einen
Knopf, statt die Toolbar zu verbreitern.

## Tooltip des Reload-Eintrags

`Reload` traegt einen Tooltip, der in einem Satz sagt, was er tut. Er steht nicht in der
`description`: Die landet bei einem Menueeintrag in der Statuszeile
(`ActionMenuItem` ruft `ActionMenu.showDescriptionInStatusBar`), nicht am Mauszeiger. Das
Zahnrad oeffnet allerdings gar kein `JPopupMenu`, sondern ueber `ActionButton` ein
Listen-Popup (`PopupFactoryImpl.ActionGroupPopup`), und dessen Eintraege lesen ihren Tooltip
aus `ActionUtil.TOOLTIP_TEXT` der Presentation (`ActionPopupStep.getTooltipTextFor` ->
`ActionItem.getTooltip`). Genau dorthin schreibt die Aktion ihn - in `update`, weil das Popup
mit der frisch aktualisierten Presentation arbeitet, nicht mit der Vorlage. Der Schluessel ist
oeffentlich und traegt keine Abkuendigung (ADR-008).

## Wofuer Reload noch gebraucht wird

Zwei Faelle deckt REQ-091 nicht ab:

- **Text, der im Editor steht, aber noch nicht gespeichert ist.** Gelesen wird von der Platte.
  `Reload` speichert deshalb zuerst die offenen Aenderungen an beiden Dateien
  (`FileDocumentManager.saveDocument`, nur fuer Dokumente, die wirklich ungespeichert sind).
- **Aenderungen, die das Dateisystem der IDE nicht meldet**, etwa in einem Verzeichnis, das sie
  nicht beobachtet. Der Abgleich ueber die Zeitstempel (`reloadIfChanged`) saehe eine neu ins
  `icons/`-Verzeichnis gelegte Datei dann gar nicht, denn sie aendert keinen der beiden
  YAML-Zeitstempel. `Reload` ruft deshalb `forceReload()`: neu einlesen ohne
  Zeitstempelvergleich und den Icon-Cache wegwerfen.

Laeuft in diesem Moment ein Schreibvorgang auf `custom.yaml`, wird nur der Icon-Cache geleert
und **nicht** neu eingelesen - der Zustand im Speicher ist dann neuer als der auf der Platte,
und ein Neueinlesen wuerde die gerade getaetigte Aenderung verwerfen.

## Hand-Aenderungen gehen beim naechsten Klick nicht verloren

Jede Aenderung an `custom.yaml` aus der Oberflaeche - Auf-/Zuklappen, Ausblenden, die
Schalter fuer Modulebene und geerbte Tasks - ruft vorher `reloadIfChanged`. Geschrieben wird
naemlich immer der **ganze** Zustand im Speicher. Ohne diesen Abgleich ueberschrieb ein
einziges Auf- oder Zuklappen eine von Hand geaenderte `custom.yaml`, solange seit der
Aenderung kein Refresh gelaufen war - nach einem "Reset to Default" etwa mit `{}`.
