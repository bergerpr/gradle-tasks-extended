---
id: ADR-030
titel: Das Plugin traegt sein Update-Repository selbst ein
betrifft:
  - src/main/kotlin/de/berger/gradletasksview/UpdateRepositoryRegistration.kt
  - src/main/kotlin/de/berger/gradletasksview/toolwindow/GradleTasksExtendedStartupActivity.kt
  - src/main/kotlin/de/berger/gradletasksview/GradleTasksBuildInfo.kt
  - src/main/resources/META-INF/plugin.xml
  - build.gradle.kts
  - gradle.properties
quelle: Wunsch des Benutzers, 2026-12-10; geprueft am Bytecode von 2026.3.1
---

Wer das Plugin per "Install Plugin from Disk" installiert, musste bisher zusaetzlich unter
Settings > Plugins > Manage Plugin Repositories die Adresse aus ADR-028 eintragen, damit die IDE
Updates anbietet. Gewuenscht war, das schon bei der Installation mitzugeben.

**Was nicht geht.** Einen Parameter bei der Installation kennt die Plattform nicht; "Install
Plugin from Disk" nimmt nur die ZIP. Die seit 2026.x vorhandene Verwaltung der Update-Quellen je
Plugin (`PluginUpdateSourceService`, `PluginUpdateSource`, `PluginUpdateSourceInitializer`) ist
vollstaendig `@ApiStatus.Internal` und damit nach ADR-008 tabu.

**Was geht.** Die Liste der eigenen Repositorys, `UpdateSettings.getStoredPluginHosts()`, traegt
keine Markierung (anders als das deprecated `getPluginHosts()`). Der Dialog der IDE aendert genau
diese Liste direkt (`PluginHostsConfigurable.apply`: `clear` und `add`), und `UpdateSettings` ist
ein `PersistentStateComponentWithModificationTracker`, speichert die Aenderung also. Steht die
Adresse dort, ordnet `PluginUpdateSourceInitializer` das Plugin beim naechsten Start diesem
Repository zu: Er sucht fuer jedes Plugin ohne Update-Quelle das eine eigene Repository, das es
anbietet - ohne Eintrag schreibt er "is not found in custom repositories" ins Log.

**Wie.** `UpdateRepositoryRegistration` laeuft in der Startaktivitaet auf dem EDT, wie der
Dialog. Eingetragen wird je Adresse genau einmal; der Merker liegt anwendungsweit in
`PropertiesComponent`. Entfernt jemand den Eintrag danach, bleibt er entfernt. Eine neue Adresse,
etwa nach einem Umzug des Repositorys, wird dagegen wieder eingetragen. Steht die Adresse schon in
der Liste - weil aus dem Repository installiert wurde -, merkt sich das Plugin das nur. Nach dem
Eintragen erscheint einmal eine Meldung mit der Adresse und dem Weg zurueck; eine Einstellung der
IDE still zu aendern, waere unhoeflich.

**Woher die Adresse kommt.** `pluginRepositoryUrl` steht in `gradle.properties`; der
Release-Workflow setzt sie zusaetzlich aus `github.repository`, damit ein Fork auf sein eigenes
Repository zeigt. `generateBuildInfo` schreibt daraus `updateRepositoryUrl`
(`.../releases/latest/download/updatePlugins.xml`, ADR-028) in die `build-info.properties`. Ein
Build ohne die Eigenschaft traegt nichts ein.

In der Sandbox traegt sich das Plugin ebenfalls ein. Das schadet dort nicht und zeigt, dass es
funktioniert.
