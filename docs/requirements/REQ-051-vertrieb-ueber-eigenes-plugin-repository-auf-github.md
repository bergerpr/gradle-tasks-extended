---
id: REQ-051
titel: Vertrieb ueber ein eigenes Plugin-Repository auf GitHub, ohne Marketplace
kategorie: vertrieb
verifiziert: manuell
betrifft:
  - docs/INSTALLATION.md
  - build.gradle.kts
  - .github/workflows/release.yml
  - src/main/kotlin/de/berger/gradletasksview/UpdateRepositoryRegistration.kt
quelle: Plan.md, "Projekt-Rahmenbedingungen"; Entscheidung des Benutzers, 2026-11-22
---

Ein Tag `v<pluginVersion>` startet den Workflow `release.yml`: Er baut, testet und
verifiziert das Plugin und haengt die ZIP und eine `updatePlugins.xml` an ein GitHub-Release.
Die IDE bekommt neue Fassungen ueber das eigene Plugin-Repository

    https://github.com/bergerpr/gradle-tasks-extended/releases/latest/download/updatePlugins.xml

wie jedes andere Plugin-Update. Ohne eingetragene Quelle meldet eine neuere IDE fuer ein per
Datei installiertes Plugin "Cannot update plugins" (ADR-028). Deshalb traegt das Plugin diese
Adresse beim ersten Start selbst ein, je Adresse genau einmal, und meldet das einmal (ADR-030).
Von Hand eintragen muss sie nur, wer direkt aus dem Repository installieren will.

`./gradlew buildPlugin` und "Install Plugin from Disk" bleiben fuer lokale Staende moeglich.

Kein JetBrains-Marketplace-Vertrieb: kein `publishPlugin`, kein `signPlugin`, keine
Produktcode- oder Obfuskierungsschritte.
