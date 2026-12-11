package de.berger.gradletasksview

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Das Plugin traegt sein Update-Repository einmal selbst ein (ADR-030). Die Entscheidung muss
 * zwei Dinge gleichzeitig leisten: eintragen, wo es fehlt, und eine bewusste Entfernung durch
 * den Benutzer respektieren - sonst kaeme der Eintrag bei jedem Start wieder.
 */
class UpdateRepositoryRegistrationTest {

    private val url = "https://github.com/bergerpr/gradle-tasks-extended/releases/latest/download/updatePlugins.xml"

    @Test
    fun `on first start the repository is added`() {
        assertEquals(RepositoryRegistration.ADD, decideRepositoryRegistration(url, null, emptyList()))
        assertEquals(RepositoryRegistration.ADD, decideRepositoryRegistration(url, null, listOf("https://example.org/plugins.xml")))
    }

    @Test
    fun `an already listed repository is only remembered`() {
        assertEquals(RepositoryRegistration.REMEMBER_ONLY, decideRepositoryRegistration(url, null, listOf(url)))
    }

    @Test
    fun `a repository the user removed after it was added stays removed`() {
        assertEquals(RepositoryRegistration.NOTHING, decideRepositoryRegistration(url, url, emptyList()))
    }

    @Test
    fun `a new address after a move of the repository is added again`() {
        val oldUrl = "https://github.com/someone/old-name/releases/latest/download/updatePlugins.xml"
        assertEquals(RepositoryRegistration.ADD, decideRepositoryRegistration(url, oldUrl, listOf(oldUrl)))
    }

    @Test
    fun `a build without an address does nothing`() {
        assertEquals(RepositoryRegistration.NOTHING, decideRepositoryRegistration("", null, emptyList()))
        assertEquals(RepositoryRegistration.NOTHING, decideRepositoryRegistration("  ", null, emptyList()))
    }

    @Test
    fun `addresses differing only in whitespace, trailing slash or case are the same`() {
        assertTrue(sameRepositoryUrl(url, " $url/ "))
        assertTrue(sameRepositoryUrl(url, url.uppercase()))
        assertFalse(sameRepositoryUrl(url, url.replace("latest", "v0.3.4")))
        assertEquals(RepositoryRegistration.REMEMBER_ONLY, decideRepositoryRegistration(url, null, listOf("$url/")))
    }
}
