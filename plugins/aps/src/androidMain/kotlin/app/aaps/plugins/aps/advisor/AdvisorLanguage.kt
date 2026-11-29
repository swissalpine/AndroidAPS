package app.aaps.plugins.aps.advisor

import app.aaps.core.interfaces.resources.LanguageTag
import java.util.Locale

/** The language the AI is asked to write in. The AI advisor and the food wizard use the same one. */
object AdvisorLanguage {

    /**
     * The English name of the language, for example "German", for the request to the AI.
     *
     * @param stored the value of `StringKey.AdvisorLanguage`
     * @param appLocale the locale of AAPS, used when no own language is chosen
     */
    fun name(stored: String, appLocale: Locale = Locale.getDefault()): String {
        val tag = LanguageTag.of(stored) ?: return appLocale.getDisplayLanguage(Locale.ENGLISH)
        // With the country, so the two kinds of Chinese and of Portuguese stay apart.
        return Locale.forLanguageTag(tag).getDisplayName(Locale.ENGLISH)
    }
}
