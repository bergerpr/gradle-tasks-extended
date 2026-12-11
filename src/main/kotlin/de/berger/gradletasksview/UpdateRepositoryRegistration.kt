package de.berger.gradletasksview

import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.updateSettings.impl.UpdateSettings

/**
 * Traegt das eigene Plugin-Repository einmal in die IDE ein (ADR-030), damit auch ein per
 * "Install Plugin from Disk" installiertes Plugin Updates bekommt - ohne den Umweg ueber
 * Settings > Plugins > Manage Plugin Repositories.
 *
 * Ein Parameter bei der Installation selbst ist nicht moeglich: Die Plattform hat dafuer keinen
 * Weg, und ihre Verwaltung der Update-Quellen je Plugin (`PluginUpdateSourceService`) ist
 * `@ApiStatus.Internal`. Die Liste der eigenen Repositorys dagegen (`UpdateSettings
 * .storedPluginHosts`) ist unmarkiert, und genau sie aendert auch der Dialog der IDE. Steht die
 * Adresse dort, ordnet die IDE das Plugin beim naechsten Start diesem Repository zu.
 *
 * Eingetragen wird je Adresse genau einmal. Entfernt jemand den Eintrag danach von Hand, bleibt
 * er entfernt - der Merker liegt anwendungsweit in [PropertiesComponent].
 */
internal object UpdateRepositoryRegistration {

    private const val REMEMBERED_URL_KEY = "de.berger.gradletasksview.registeredUpdateRepository"

    /**
     * Prueft und traegt gegebenenfalls ein. Laeuft auf dem EDT, wie der Dialog der IDE, der
     * dieselbe Liste aendert.
     *
     * @return die eingetragene Adresse, oder `null`, wenn nichts zu tun war
     */
    fun registerOnce(): String? {
        val url = GradleTasksBuildInfo.updateRepositoryUrl
        val properties = PropertiesComponent.getInstance()
        val hosts = UpdateSettings.getInstance().storedPluginHosts
        return when (decideRepositoryRegistration(url, properties.getValue(REMEMBERED_URL_KEY), hosts)) {
            RepositoryRegistration.NOTHING -> null
            RepositoryRegistration.REMEMBER_ONLY -> {
                properties.setValue(REMEMBERED_URL_KEY, url)
                LOG.info("Plugin-Repository $url war schon eingetragen")
                null
            }
            RepositoryRegistration.ADD -> {
                hosts.add(url)
                properties.setValue(REMEMBERED_URL_KEY, url)
                LOG.info("Plugin-Repository $url eingetragen (ADR-030)")
                url
            }
        }
    }

    private val LOG = logger<UpdateRepositoryRegistration>()
}

/** Was [UpdateRepositoryRegistration] zu tun hat. */
internal enum class RepositoryRegistration {
    /** Keine Adresse im Build, oder diese Adresse wurde schon einmal behandelt. */
    NOTHING,

    /** Die Adresse steht schon in der Liste, etwa weil aus dem Repository installiert wurde. */
    REMEMBER_ONLY,

    /** Eintragen und merken. */
    ADD,
}

/**
 * Die Entscheidung ohne Plattform, damit sie ohne IDE testbar ist.
 *
 * @param url die Adresse aus dem Build, leer wenn der Build keine kennt
 * @param rememberedUrl die zuletzt behandelte Adresse, `null` beim ersten Start
 * @param storedHosts die eigenen Plugin-Repositorys der IDE
 */
internal fun decideRepositoryRegistration(
    url: String,
    rememberedUrl: String?,
    storedHosts: Collection<String>,
): RepositoryRegistration = when {
    url.isBlank() -> RepositoryRegistration.NOTHING
    // Schon einmal behandelt: Hat jemand den Eintrag seither entfernt, bleibt das so. Eine neue
    // Adresse - etwa nach einem Umzug des Repositorys - wird dagegen wieder eingetragen.
    rememberedUrl != null && sameRepositoryUrl(rememberedUrl, url) -> RepositoryRegistration.NOTHING
    storedHosts.any { sameRepositoryUrl(it, url) } -> RepositoryRegistration.REMEMBER_ONLY
    else -> RepositoryRegistration.ADD
}

/** Gleiche Adresse trotz Leerraum, abschliessendem `/` oder anderer Schreibweise. */
internal fun sameRepositoryUrl(a: String, b: String): Boolean =
    a.trim().trimEnd('/').equals(b.trim().trimEnd('/'), ignoreCase = true)
