package app.aaps.plugins.aps.advisor

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.util.Locale

class AdvisorLanguageTest {

    @Test
    fun `without an own choice the language of AAPS is used`() {
        assertThat(AdvisorLanguage.name("default", Locale.ENGLISH)).isEqualTo("English")
        assertThat(AdvisorLanguage.name("default", Locale.GERMANY)).isEqualTo("German")
    }

    @Test
    fun `an own choice wins over the language of AAPS`() {
        assertThat(AdvisorLanguage.name("de", Locale.ENGLISH)).isEqualTo("German")
    }

    @Test
    fun `stored values that are not language tags are read correctly`() {
        assertThat(AdvisorLanguage.name("dk", Locale.ENGLISH)).isEqualTo("Danish")
        assertThat(AdvisorLanguage.name("pt_BR", Locale.ENGLISH)).isEqualTo("Portuguese (Brazil)")
        assertThat(AdvisorLanguage.name("zh_TW", Locale.ENGLISH)).isEqualTo("Chinese (Taiwan)")
        assertThat(AdvisorLanguage.name("zh_CN", Locale.ENGLISH)).isEqualTo("Chinese (China)")
    }
}
