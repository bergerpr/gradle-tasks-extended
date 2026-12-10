package de.berger.gradletasksview.persistence

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Die Ansicht baut sich neu auf, sobald das Dateisystem eine Aenderung im
 * Konfigurationsverzeichnis meldet (REQ-091). Das VFS meldet dabei jede Dateiaenderung der IDE;
 * welche davon die Konfiguration betreffen, entscheidet allein diese Pfadlogik. Ein Fehler hier
 * heisst entweder "Aenderung kommt nicht an" oder "Neuaufbau bei jeder fremden Datei".
 */
class ConfigDirChangeTest {

    private val dir = "C:/work/project/gradle/gradle_tasks_extended"

    private fun classify(vararg paths: String, ignoreCase: Boolean = false) =
        classifyConfigDirChange(dir, paths.asSequence(), ignoreCase)

    @Test
    fun `either YAML file counts as a configuration change`() {
        assertEquals(ConfigDirChange(configFiles = true, icons = false), classify("$dir/default.yaml"))
        assertEquals(ConfigDirChange(configFiles = true, icons = false), classify("$dir/custom.yaml"))
    }

    @Test
    fun `a file in the icons directory or the directory itself counts as an icon change`() {
        assertEquals(ConfigDirChange(configFiles = false, icons = true), classify("$dir/icons/smile.svg"))
        assertEquals(ConfigDirChange(configFiles = false, icons = true), classify("$dir/icons/nested/app_dark.svg"))
        assertEquals(ConfigDirChange(configFiles = false, icons = true), classify("$dir/icons"))
    }

    @Test
    fun `the configuration directory itself or a parent of it touches everything`() {
        val everything = ConfigDirChange(configFiles = true, icons = true)
        assertEquals(everything, classify(dir))
        assertEquals(everything, classify("C:/work/project/gradle"))
        assertEquals(everything, classify("C:/work/project"))
    }

    @Test
    fun `other files in the configuration directory change nothing`() {
        assertFalse(classify("$dir/README.md").isRelevant)
        assertFalse(classify("$dir/default.yaml.bak").isRelevant)
        assertFalse(classify("$dir/iconsets/smile.svg").isRelevant)
    }

    @Test
    fun `paths outside the configuration directory change nothing`() {
        assertFalse(classify("C:/work/project/build.gradle.kts").isRelevant)
        assertFalse(classify("C:/work/project/gradle/libs.versions.toml").isRelevant)
        assertFalse(classify("C:/work/other/gradle/gradle_tasks_extended/default.yaml").isRelevant)
    }

    @Test
    fun `a sibling directory sharing the name as a prefix is not the configuration directory`() {
        assertFalse(classify("C:/work/project/gradle/gradle_tasks_extended2/default.yaml").isRelevant)
        assertFalse(classify("C:/work/project/gradle/gradle_tasks_extended2").isRelevant)
    }

    @Test
    fun `several paths combine their effects`() {
        assertEquals(
            ConfigDirChange(configFiles = true, icons = true),
            classify("C:/work/project/src/Main.kt", "$dir/custom.yaml", "$dir/icons/app.svg")
        )
    }

    @Test
    fun `case is ignored only where the file system ignores it`() {
        val shouted = "C:/WORK/Project/gradle/GRADLE_TASKS_EXTENDED/Default.yaml"
        assertFalse(classify(shouted, ignoreCase = false).isRelevant)
        assertEquals(ConfigDirChange(configFiles = true, icons = false), classify(shouted, ignoreCase = true))
    }

    @Test
    fun `trailing slashes on either side do not matter`() {
        assertEquals(
            ConfigDirChange(configFiles = false, icons = true),
            classifyConfigDirChange("$dir/", sequenceOf("$dir/icons/"), ignoreCase = false)
        )
    }

    @Test
    fun `no changed paths means no change`() {
        assertFalse(classify().isRelevant)
    }
}
