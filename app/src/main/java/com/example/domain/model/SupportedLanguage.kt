package com.example.domain.model

import java.util.Locale

data class SupportedLanguage(
    val code: String,
    val bcp47Tag: String,
    val frenchName: String,
    val nativeName: String,
    val flagEmoji: String,
) {
    fun toLocale(): Locale = Locale.forLanguageTag(bcp47Tag)
}

object LanguageCatalog {
    val FR = SupportedLanguage("fr", "fr-FR", "Français", "Français", "🇫🇷")
    val EN = SupportedLanguage("en", "en-US", "Anglais", "English", "🇺🇸")
    val ES = SupportedLanguage("es", "es-ES", "Espagnol", "Español", "🇪🇸")
    val DE = SupportedLanguage("de", "de-DE", "Allemand", "Deutsch", "🇩🇪")
    val IT = SupportedLanguage("it", "it-IT", "Italien", "Italiano", "🇮🇹")
    val PT = SupportedLanguage("pt", "pt-PT", "Portugais", "Português", "🇵🇹")
    val AR = SupportedLanguage("ar", "ar-SA", "Arabe", "العربية", "🇸🇦")
    val JA = SupportedLanguage("ja", "ja-JP", "Japonais", "日本語", "🇯🇵")
    val KO = SupportedLanguage("ko", "ko-KR", "Coréen", "한국어", "🇰🇷")
    val ZH = SupportedLanguage("zh", "zh-CN", "Chinois", "中文", "🇨🇳")

    val all: List<SupportedLanguage> = listOf(FR, EN, ES, DE, IT, PT, AR, JA, KO, ZH)

    fun findByCode(code: String): SupportedLanguage =
        all.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EN
}

data class QuickPhrase(
    val id: String,
    val translations: Map<String, String>
) {
    fun textFor(language: SupportedLanguage): String =
        translations[language.code] ?: translations["fr"] ?: ""
}

object QuickPhraseCatalog {
    val phrases: List<QuickPhrase> = listOf(
        QuickPhrase(
            id = "hello_how_are_you",
            translations = mapOf(
                "fr" to "Bonjour, comment allez-vous aujourd'hui ?",
                "en" to "Hello, how are you doing today?",
                "es" to "Hola, ¿cómo está usted hoy?",
                "de" to "Hallo, wie geht es Ihnen heute?",
                "it" to "Ciao, come sta oggi?",
                "pt" to "Olá, como está hoje?",
                "ar" to "مرحباً، كيف حالك اليوم؟",
                "ja" to "こんにちは、今日の調子はいかがですか？",
                "ko" to "안녕하세요, 오늘 기분이 어떠세요?",
                "zh" to "你好，你今天好吗？"
            )
        ),
        QuickPhrase(
            id = "train_station",
            translations = mapOf(
                "fr" to "Excusez-moi, où se trouve la gare la plus proche ?",
                "en" to "Excuse me, where is the nearest train station?",
                "es" to "Disculpe, ¿dónde está la estación de tren más cercana?",
                "de" to "Entschuldigung, wo ist der nächste Bahnhof?",
                "it" to "Mi scusi, dov'è la stazione ferroviaria più vicina?",
                "pt" to "Com licença, onde fica a estação de comboios mais próxima?",
                "ar" to "عذراً، أين تقع أقرب محطة قطار؟",
                "ja" to "すみません、一番近い駅はどこですか？",
                "ko" to "실례합니다, 가장 가까운 기차역이 어디인가요?",
                "zh" to "请问最近的火车站在哪里？"
            )
        ),
        QuickPhrase(
            id = "order_coffee",
            translations = mapOf(
                "fr" to "Je voudrais un café et un verre d'eau, s'il vous plaît.",
                "en" to "I would like a coffee and a glass of water, please.",
                "es" to "Quisiera un café y un vaso de agua, por favor.",
                "de" to "Ich hätte gern einen Kaffee und ein Glas Wasser, bitte.",
                "it" to "Vorrei un caffè e un bicchiere d'acqua, per favore.",
                "pt" to "Gostaria de um café e um copo de água, por favor.",
                "ar" to "أريد قهوة وكوباً من الماء من فضلك.",
                "ja" to "コーヒーと水をグラス一杯お願いします。",
                "ko" to "커피 한 잔과 물 한 잔 주세요.",
                "zh" to "请给我一杯咖啡和一杯水。"
            )
        ),
        QuickPhrase(
            id = "speak_slowly",
            translations = mapOf(
                "fr" to "Pouvez-vous parler un peu plus lentement ?",
                "en" to "Could you speak a little more slowly?",
                "es" to "¿Podría hablar un poco más despacio?",
                "de" to "Könnten Sie etwas langsamer sprechen?",
                "it" to "Può parlare un po' più lentamente?",
                "pt" to "Pode falar um pouco mais devagar?",
                "ar" to "هل يمكنك التحدث ببطء أكثر قليلاً؟",
                "ja" to "もう少しゆっくり話していただけますか？",
                "ko" to "조금만 더 천천히 말씀해 주시겠어요?",
                "zh" to "您能说得慢一点吗？"
            )
        )
    )
}
