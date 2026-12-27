package com.example.sublive

data class Lang(val code: String, val name: String, val modelUrl: String)

object Langs {
    private const val B = "https://alphacephei.com/vosk/models/"

    const val TARGET = "fa" // Persian

    val all = listOf(
        Lang("en", "انگلیسی", B + "vosk-model-small-en-us-0.15.zip"),
        Lang("es", "اسپانیایی", B + "vosk-model-small-es-0.42.zip"),
        Lang("fr", "فرانسوی", B + "vosk-model-small-fr-0.22.zip"),
        Lang("de", "آلمانی", B + "vosk-model-small-de-0.15.zip"),
        Lang("ru", "روسی", B + "vosk-model-small-ru-0.22.zip"),
        Lang("tr", "ترکی", B + "vosk-model-small-tr-0.3.zip"),
        Lang("it", "ایتالیایی", B + "vosk-model-small-it-0.22.zip"),
        Lang("zh", "چینی", B + "vosk-model-small-cn-0.22.zip"),
        Lang("ja", "ژاپنی", B + "vosk-model-small-ja-0.22.zip"),
        Lang("ko", "کره‌ای", B + "vosk-model-small-ko-0.22.zip"),
        Lang("hi", "هندی", B + "vosk-model-small-hi-0.22.zip")
    )

    val defaults = setOf("en", "es", "fr", "de", "ru", "tr")

    fun byCodes(codes: Collection<String>) = all.filter { it.code in codes }
}
