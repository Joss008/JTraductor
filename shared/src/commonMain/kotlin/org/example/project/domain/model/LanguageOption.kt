package org.example.project.domain.model

data class LanguageOption(
    val code: String,
    val bcp47Tag: String,
    val displayName: String,
    val nativeName: String,
    val badgeCode: String
) {
    companion object {
        val SPANISH = LanguageOption(
            code = "es",
            bcp47Tag = "es-ES",
            displayName = "Español",
            nativeName = "Español",
            badgeCode = "ES"
        )
        val ENGLISH = LanguageOption(
            code = "en",
            bcp47Tag = "en-US",
            displayName = "Inglés",
            nativeName = "English",
            badgeCode = "EN"
        )
        val PORTUGUESE = LanguageOption(
            code = "pt",
            bcp47Tag = "pt-BR",
            displayName = "Portugués",
            nativeName = "Português",
            badgeCode = "PT"
        )
        val FRENCH = LanguageOption(
            code = "fr",
            bcp47Tag = "fr-FR",
            displayName = "Francés",
            nativeName = "Français",
            badgeCode = "FR"
        )
        val GERMAN = LanguageOption(
            code = "de",
            bcp47Tag = "de-DE",
            displayName = "Alemán",
            nativeName = "Deutsch",
            badgeCode = "DE"
        )
        val JAPANESE = LanguageOption(
            code = "ja",
            bcp47Tag = "ja-JP",
            displayName = "Japonés",
            nativeName = "日本語",
            badgeCode = "JA"
        )
        val ITALIAN = LanguageOption(
            code = "it",
            bcp47Tag = "it-IT",
            displayName = "Italiano",
            nativeName = "Italiano",
            badgeCode = "IT"
        )
        val KOREAN = LanguageOption(
            code = "ko",
            bcp47Tag = "ko-KR",
            displayName = "Coreano",
            nativeName = "한국어",
            badgeCode = "KO"
        )
        val MANDARIN = LanguageOption(
            code = "zh",
            bcp47Tag = "zh-CN",
            displayName = "Chino",
            nativeName = "中文",
            badgeCode = "ZH"
        )

        val SUPPORTED_LANGUAGES: List<LanguageOption> = listOf(
            SPANISH,
            ENGLISH,
            PORTUGUESE,
            FRENCH,
            GERMAN,
            JAPANESE,
            ITALIAN,
            KOREAN,
            MANDARIN
        )
    }
}
