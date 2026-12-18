package eu.kanade.domain.source.interactor

import dev.zacsweers.metro.Inject
import eu.kanade.domain.source.service.SourcePreferences

@Inject
class ToggleLanguage(
    val preferences: SourcePreferences,
) {

    fun await(language: String) {
        synchronized(preferences.enabledLanguages) {
            val enabled = preferences.enabledLanguages.get()
            preferences.enabledLanguages.set(if (language in enabled) enabled - language else enabled + language)
        }
    }
}
