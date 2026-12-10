---
id: REQ-072
titel: Zuruecksetzen der persoenlichen Abweichungen
kategorie: persistenz
verifiziert: visuell
betrifft:
  - src/main/kotlin/de/berger/gradletasksview/actions/GradleTaskResetExpandStateAction.kt
  - src/main/kotlin/de/berger/gradletasksview/persistence/GradleTasksViewConfigStore.kt
quelle: Erweiterung ueber Plan.md hinaus
---

Ein Toolbar-Button loescht `custom.yaml`, sodass wieder ausschliesslich `default.yaml` gilt.

Zurueckgesetzt wird damit alles, was in dieser Datei steht: Expand/Collapse-Zustand, eigene
Icons, die Feststellbuttons fuer Modulgliederung (REQ-074) und geerbte Sammelzeilen
(REQ-088) sowie persoenliche ausgeblendete Knoten (REQ-075). Das ist konsistent - alles vom
Benutzer Gesetzte liegt an einem Ort -, geht aber ueber den Expand-Zustand hinaus und soll
deshalb bewusst so benannt sein.

Das ist der einzige Weg, persoenliche Abweichungen zurueckzusetzen - insbesondere geschieht
das **nicht** mehr automatisch beim Wechsel in den Modus `Default`, siehe ADR-003.

Wie jede andere Aenderung an `custom.yaml` liest das Zuruecksetzen zuerst eine seither
geaenderte `default.yaml` ein und merkt sich danach nur den Zeitstempel der geloeschten
`custom.yaml`. Frueher galten dabei beide Dateien als gelesen, und eine etwa per `git pull`
geaenderte `default.yaml` blieb bis zum naechsten "Reload" unbeachtet.
