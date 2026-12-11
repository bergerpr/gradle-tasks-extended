package de.berger.gradletasksview.persistence

/**
 * Aufbau des Konfigurationsverzeichnisses im Wurzelverzeichnis des Gradle-Builds (REQ-070,
 * REQ-092, [chooseConfigRoot]). Der Store liest von dort, und [classifyConfigDirChange] erkennt
 * an denselben Namen, ob eine Dateiaenderung die Konfiguration betrifft - beide muessen exakt
 * dieselben Namen benutzen, deshalb stehen sie an einer Stelle.
 */
object ConfigDirLayout {
    const val RELATIVE_PATH = "gradle/gradle_tasks_extended"
    const val DEFAULT_FILE = "default.yaml"
    const val CUSTOM_FILE = "custom.yaml"
    const val ICONS_DIR = "icons"
}

/**
 * Welche Teile der Konfiguration eine Reihe geaenderter Pfade beruehrt (REQ-091).
 *
 * @property configFiles eine der beiden YAML-Dateien kann sich geaendert haben
 * @property icons im `icons/`-Verzeichnis kann sich etwas geaendert haben
 */
data class ConfigDirChange(val configFiles: Boolean, val icons: Boolean) {
    val isRelevant: Boolean get() = configFiles || icons
}

/**
 * Ordnet geaenderte Pfade dem Konfigurationsverzeichnis [configDir] zu. Reine Pfadlogik ohne
 * Plattform, damit sie ohne IDE testbar ist; [configDir] und [changedPaths] sind
 * systemunabhaengige Pfade mit `/`, wie sie das virtuelle Dateisystem der IDE liefert.
 *
 * - `default.yaml` oder `custom.yaml` -> [ConfigDirChange.configFiles]
 * - das `icons/`-Verzeichnis selbst oder etwas darin -> [ConfigDirChange.icons]
 * - das Konfigurationsverzeichnis selbst oder eines seiner Elternverzeichnisse, angelegt,
 *   geloescht, verschoben oder umbenannt (etwa beim Wechsel des Branches) -> beides
 *
 * Alles andere, auch eine weitere Datei im Verzeichnis wie eine README, aendert an der Ansicht
 * nichts. Verglichen wird an Segmentgrenzen: `gradle_tasks_extended2/default.yaml` gehoert
 * nicht dazu. [ignoreCase] ist fuer Dateisysteme gedacht, die Gross- und Kleinschreibung nicht
 * unterscheiden.
 */
fun classifyConfigDirChange(configDir: String, changedPaths: Sequence<String>, ignoreCase: Boolean): ConfigDirChange {
    val dir = configDir.trimEnd('/')
    val iconsDir = "$dir/${ConfigDirLayout.ICONS_DIR}"
    val defaultFile = "$dir/${ConfigDirLayout.DEFAULT_FILE}"
    val customFile = "$dir/${ConfigDirLayout.CUSTOM_FILE}"

    var configFiles = false
    var icons = false
    for (changed in changedPaths) {
        val path = changed.trimEnd('/')
        when {
            dir.isSameOrBelow(path, ignoreCase) -> {
                configFiles = true
                icons = true
            }
            path.isSameOrBelow(iconsDir, ignoreCase) -> icons = true
            path.equals(defaultFile, ignoreCase) || path.equals(customFile, ignoreCase) -> configFiles = true
        }
        if (configFiles && icons) break
    }
    return ConfigDirChange(configFiles = configFiles, icons = icons)
}

/** `true`, wenn dieser Pfad [ancestor] selbst ist oder darunter liegt. */
private fun String.isSameOrBelow(ancestor: String, ignoreCase: Boolean): Boolean =
    equals(ancestor, ignoreCase) || startsWith("$ancestor/", ignoreCase)
