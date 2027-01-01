package com.example

import com.example.data.ChatMessage
import com.example.data.ImageAspectOption
import com.example.data.ImageStylePreset
import com.example.data.LanguageCatalog
import com.example.data.WaqarAiService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaqarUnitTest {

    @Test
    fun languageCatalog_containsCoreLanguagesAndFallbacks() {
        assertTrue(LanguageCatalog.all.size >= 24)
        assertEquals("Urdu", LanguageCatalog.byCode("ur").englishName)
        assertTrue(LanguageCatalog.byCode("ur").isRtl)
        assertEquals("Punjabi (Shahmukhi)", LanguageCatalog.byCode("pa-PK").englishName)
        assertTrue(LanguageCatalog.byCode("pa-PK").isRtl)
        assertEquals("Punjabi (Gurmukhi)", LanguageCatalog.byCode("pa-IN").englishName)
        assertFalse(LanguageCatalog.byCode("pa-IN").isRtl)
        assertEquals("auto", LanguageCatalog.byCode("unknown-xx").code)
    }

    @Test
    fun isRtlText_detectsScriptsAccurately() {
        assertTrue(LanguageCatalog.isRtlText("السلام علیکم آپ کیسے ہیں؟"))
        assertTrue(LanguageCatalog.isRtlText("کیہ حال اے؟"))
        assertTrue(LanguageCatalog.isRtlText("مرحبا بك"))
        assertFalse(LanguageCatalog.isRtlText("Hello Waqar AI"))
        assertFalse(LanguageCatalog.isRtlText("ਸਤਿ ਸ੍ਰੀ ਅਕਾਲ"))
    }

    @Test
    fun sanitizeChatHistory_enforcesStrictAlternation() {
        val service = WaqarAiService()
        val messyHistory = listOf(
            ChatMessage(role = "model", text = "Leading model reply"),
            ChatMessage(role = "user", text = "Hi"),
            ChatMessage(role = "user", text = "How are you?"),
            ChatMessage(role = "model", text = "I am great!"),
            ChatMessage(role = "user", text = ""),
        )
        val sanitized = service.sanitizeChatHistory(messyHistory)
        assertEquals(2, sanitized.size)
        assertEquals("user", sanitized[0].first)
        assertEquals("Hi\n\nHow are you?", sanitized[0].second)
        assertEquals("model", sanitized[1].first)
        assertEquals("I am great!", sanitized[1].second)
    }

    @Test
    fun sanitizeChatHistory_handlesEmptyAndOnlyModel() {
        val service = WaqarAiService()
        assertTrue(service.sanitizeChatHistory(emptyList()).isEmpty())
        assertTrue(
            service.sanitizeChatHistory(
                listOf(ChatMessage(role = "model", text = "Only model"))
            ).isEmpty()
        )
    }

    @Test
    fun imagePresets_coverStylesAndAspectRatios() {
        assertTrue(ImageStylePreset.entries.size >= 5)
        assertTrue(ImageAspectOption.entries.any { it.apiRatio == "1:1" })
        assertTrue(ImageAspectOption.entries.any { it.apiRatio == "16:9" })
        assertTrue(ImageAspectOption.entries.any { it.apiRatio == "9:16" })
    }
}
