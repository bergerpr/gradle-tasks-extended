---
id: ADR-013
titel: Erster Refresh wird mit steigendem Abstand wiederholt
betrifft:
  - src/main/kotlin/de/berger/gradletasksview/ui/GradleTaskViewRefresher.kt
  - src/main/kotlin/de/berger/gradletasksview/ui/GradleTasksTree.kt
quelle: Ursachenanalyse aus einer manuellen Testsitzung
---

**Abgeloest durch ADR-029.** Die Wiederholschleife gibt es nicht mehr; den Neuaufbau mit Daten
loest beim Start `ExternalProjectsManager.runWhenInitialized` aus. Die Annahme unten, es gebe
kein verlaessliches "Daten bereit"-Signal, war falsch - und die Schleife gab nach 7,5 s auf,
waehrend das Laden auf einer echten Installation bis zu 9,3 s dauerte. Was folgt, ist der
damalige Stand.

`scheduleInitialRefreshWithRetry()` wiederholt den allerersten Refresh bei leerem Ergebnis
automatisch mit steigendem Abstand (500 ms, 1 s, 2 s, 4 s).

Ohne das blieb die Baumansicht direkt nach dem IDE-Start leer, bis der Benutzer von Hand den
Modus wechselte. Der von `attach()` ausgeloeste erste Refresh kann laufen, bevor die bereits
importierten Projektdaten ueber `ProjectDataManager` verfuegbar sind - besonders, wenn das
ToolWindow beim Projektstart aus einer vorherigen Sitzung wiederhergestellt wird.

Auf ein Event zu warten funktioniert hier nicht: Da kein **neuer** Sync stattfindet, sondern
nur der Cache uebernommen wird, feuert `ProjectDataImportListener.onImportFinished` nicht
zuverlaessig, und ein anderes verlaessliches "Daten bereit"-Signal existiert nicht. Auch der
`onFirstShown`-Hook half nicht, weil ein wiederhergestelltes ToolWindow sofort als sichtbar
gilt und damit keinen zeitlichen Abstand bringt.

Der Backoff ist bewusst pragmatisch: Er kommt ohne exaktes Wissen ueber den tatsaechlichen
Bereitschaftszeitpunkt aus.
