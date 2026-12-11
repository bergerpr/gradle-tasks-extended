package de.berger.gradletasksview.persistence

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Die Konfiguration liegt im Wurzelverzeichnis des verknuepften Gradle-Builds und entsteht nur
 * dort (REQ-092). Diese Regel entscheidet, ob in einem Ordner ohne Gradle-Build ueberhaupt etwas
 * angelegt wird und wohin die Dateien kommen, wenn der Build in einem Unterordner liegt.
 */
class ConfigLocationTest {

    private val base = "C:/work/repo"

    private fun choose(vararg roots: String, base: String? = this.base, ignoreCase: Boolean = false) =
        chooseConfigRoot(base, roots.toList(), ignoreCase)

    @Test
    fun `without a linked Gradle build there is no configuration`() {
        assertNull(choose())
        assertNull(choose(base = null))
    }

    @Test
    fun `a build in the project directory itself is the usual case`() {
        assertEquals(base, choose(base))
    }

    @Test
    fun `a build in a subfolder of a plain directory gets the configuration`() {
        assertEquals("$base/backend", choose("$base/backend"))
    }

    @Test
    fun `the build at the project directory wins over one in a subfolder`() {
        assertEquals(base, choose("$base/tools", base))
    }

    @Test
    fun `among subfolder builds the one nearest to the project directory wins`() {
        assertEquals("$base/backend", choose("$base/services/payment", "$base/backend"))
    }

    @Test
    fun `builds at the same depth are chosen alphabetically, not by the order the IDE lists them`() {
        assertEquals("$base/api", choose("$base/web", "$base/api"))
        assertEquals("$base/api", choose("$base/api", "$base/web"))
    }

    @Test
    fun `a build inside the project directory wins over one linked from elsewhere`() {
        assertEquals("$base/deep/nested/build", choose("C:/other", "$base/deep/nested/build"))
    }

    @Test
    fun `a sibling directory sharing the name as a prefix is not inside the project directory`() {
        assertEquals("C:/work/repo-tools", choose("C:/work/repo-tools", base = base))
        assertEquals("$base/x/y", choose("C:/work/repo2", "$base/x/y"))
    }

    @Test
    fun `without a project directory the shortest path wins`() {
        assertEquals("C:/b", choose("C:/a/deeper", "C:/b", base = null))
    }

    @Test
    fun `case is ignored only where the file system ignores it`() {
        assertEquals("C:/WORK/Repo", choose("C:/WORK/Repo", "$base/backend", ignoreCase = true))
        assertEquals("$base/backend", choose("C:/WORK/Repo", "$base/backend", ignoreCase = false))
    }

    @Test
    fun `trailing slashes, blanks and duplicates do not matter`() {
        assertEquals("$base/backend", choose("$base/backend/", "", "$base/backend", base = "$base/"))
    }
}
