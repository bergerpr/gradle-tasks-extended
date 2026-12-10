---
id: ADR-029
titel: Erster Refresh haengt am Ladesignal der Plattform statt an einer Wiederholschleife
betrifft:
  - src/main/kotlin/de/berger/gradletasksview/ui/GradleTaskViewRefresher.kt
ersetzt_vorgabe: ADR-013 (Wiederholschleife mit 500 ms / 1 s / 2 s / 4 s Abstand)
quelle: Ursachenanalyse "Ansicht aktualisiert sich ab und zu nicht", geprueft am Bytecode von 2026.3.1 und am idea.log einer echten Installation
---

Die Ansicht liest ihre Tasks aus dem Datenspeicher der IDE
(`ProjectDataManager.getExternalProjectsData` -> `ExternalProjectsDataStorage.list`). Beim
Projektstart ist dieser Speicher leer, bis `ExternalSystemStartupActivity` den beim letzten
Sync zwischengespeicherten Stand von der Platte laedt (`ExternalProjectsManagerImpl.init()` ->
`ExternalProjectsDataStorage.load()`). Ein Import-Ereignis sendet sie dabei nicht.

ADR-013 hat das mit einer Wiederholschleife ueberbrueckt: Versuche 0 s, 0,5 s, 1,5 s, 3,5 s und
7,5 s nach dem Anlegen des ToolWindows, danach keine mehr. Im `idea.log` einer echten
Installation (2026.3) kam "Load external projects data" bis zu 9,3 s nach dem Oeffnen des
Projekts, mehrfach nach mehr als 5 s. Lief die Schleife vorher aus und gab es beim Start keinen
Sync, blieb die Ansicht leer, bis jemand "Reload" klickte - je nach Dauer des Starts, also ab und
zu. Ausserdem brach jeder andere Refresh in dieser Phase (Suche, Moduswechsel, Schalter) die
Schleife ab und ersetzte sie durch einen einzigen Versuch.

ADR-013 ging davon aus, dass es kein verlaessliches "Daten bereit"-Signal gibt. Es gibt eines:
`ExternalProjectsManager.runWhenInitialized(Runnable)`. Am Bytecode geprueft: `init()` laedt den
Speicher synchron, setzt erst danach `isInitializationFinished` und fuehrt dann die gesammelten
Runnables per `invokeLater` aus. Ist die Initialisierung schon vorbei, laeuft ein neues Runnable
gleich (ebenfalls per `invokeLater`). Die Methode traegt keine Markierung - anders als
`runWhenInitializedInBackground`, die `@ApiStatus.Experimental` ist und deshalb nicht verwendet
wird. Der Refresher meldet sich in seinem Konstruktor dort an; die Wiederholschleife ist
entfallen.

`ExternalSystemStartupActivity` ist eine `ProjectActivity`, und die startet `StartupManagerImpl`
unabhaengig von `DumbAware` sofort. Wann die Daten da sind, haengt also nicht an der
Indizierung, sondern allein daran, wie stark der Start ausgelastet ist.

## Gescheiterter Import

Neu aufgebaut wird auch bei `onImportFailed`, nicht nur bei `onImportFinished`. Den
Datenspeicher beschreibt schon das Ende der Gradle-Aufloesung
(`ExternalSystemResolveProjectTask.setState` -> `ProjectDataManagerImpl.updateExternalProjectData`),
bevor `ProjectDataManagerImpl.importData` die Daten in die IDE uebernimmt und
`onImportFinished` sendet. Scheitert dort ein Import-Schritt, kommt stattdessen
`onImportFailed`, waehrend der Speicher die neuen Daten schon haelt. Verwendet wird die
Ueberladung mit `Throwable`; die mit nur dem Pfad ist deprecated.

## Nebenlaeufigkeit

Refreshs werden aus mehreren Threads angefordert: Toolbar und Suche auf dem EDT, das
Import-Ereignis aus dem Thread des Imports, `runWhenInitialized` per `invokeLater`. Den
laufenden Job abzubrechen und den neuen zu setzen geschieht deshalb unter einer Sperre - sonst
konnten zwei Anforderungen denselben alten Job abbrechen, und einer der beiden neuen lief
unbeaufsichtigt weiter. Die Abos am Message Bus haengen am Scope des Dienstes, nicht am Projekt,
damit sie auch beim Entladen des Plugins enden.

## Diagnose

Jeder Neuaufbau schreibt mit der Debug-Kategorie `#de.berger.gradletasksview` (Help > Diagnostic
Tools > Debug Log Settings) seinen Anlass und die Zahl der geladenen Tasks ins `idea.log`. Ohne
das liess sich das Auslaufen der Schleife im Log nur indirekt erschliessen.
