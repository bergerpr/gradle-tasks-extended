package de.berger.gradletasksview.persistence

/**
 * Waehlt das Verzeichnis, unter dem die Konfiguration liegt (REQ-092): das Wurzelverzeichnis
 * eines mit der IDE verknuepften Gradle-Builds, nicht das des IDE-Projekts. Beide sind meist
 * dasselbe; verschieden sind sie, wenn ein Ordner geoeffnet wird, der selbst kein Gradle-Build
 * ist, aber einen in einem Unterordner enthaelt. Die Konfiguration gehoert dann zu diesem Build -
 * dort liegen auch Wrapper und Version Catalog unter `gradle/`.
 *
 * - kein verknuepfter Build -> `null`: Es gibt keine Konfiguration, und es wird nichts angelegt.
 * - ein Build liegt im Projektverzeichnis selbst -> dieses (der Normalfall).
 * - sonst der Build, der dem Projektverzeichnis am naechsten liegt: zuerst Builds innerhalb des
 *   Projektverzeichnisses, dann der mit den wenigsten Pfadsegmenten, bei Gleichstand der
 *   alphabetisch erste. Die Regel ist bewusst eindeutig: Sind mehrere Builds verknuepft, haengt
 *   die Wahl nicht von der Reihenfolge ab, in der die IDE sie liefert.
 *
 * Reine Pfadlogik ohne Plattform, damit sie ohne IDE testbar ist. Alle Pfade sind
 * systemunabhaengig mit `/`; [ignoreCase] ist fuer Dateisysteme gedacht, die Gross- und
 * Kleinschreibung nicht unterscheiden.
 */
fun chooseConfigRoot(projectBasePath: String?, linkedGradleRoots: Collection<String>, ignoreCase: Boolean): String? {
    val roots = linkedGradleRoots.map { it.trimEnd('/') }.filter { it.isNotEmpty() }.distinct()
    if (roots.isEmpty()) return null

    val base = projectBasePath?.trimEnd('/')?.takeIf { it.isNotEmpty() }
    if (base != null) roots.firstOrNull { it.equals(base, ignoreCase) }?.let { return it }

    return roots.sortedWith(
        compareBy<String>(
            { base == null || !it.startsWith("$base/", ignoreCase) },
            { root -> root.count { it == '/' } },
            { it },
        )
    ).first()
}
