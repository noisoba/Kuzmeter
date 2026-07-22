package com.kuzma.metr.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume

data class TtsVoiceOption(
    val name: String,
    val label: String,
)

suspend fun queryTtsVoices(
    context: Context,
    languageTag: String?,
): List<TtsVoiceOption> = suspendCancellableCoroutine { cont ->
    val appContext = context.applicationContext
    var tts: TextToSpeech? = null
    tts = TextToSpeech(appContext) { status ->
        if (!cont.isActive) {
            tts?.shutdown()
            return@TextToSpeech
        }
        if (status != TextToSpeech.SUCCESS) {
            tts?.shutdown()
            cont.resume(emptyList())
            return@TextToSpeech
        }

        val voices = tts?.voices.orEmpty()
        val targetLocale = languageTag?.let(Locale::forLanguageTag) ?: Locale.getDefault()
        val filtered = voices
            .filter { it.locale.language == targetLocale.language }
            .ifEmpty { voices.filter { it.locale.language == Locale.ENGLISH.language } }
            .sortedWith(
                compareBy<Voice> {
                    val name = it.name.lowercase(Locale.ROOT)
                    when {
                        "male" in name || "mascul" in name -> 0
                        "female" in name || "fem" in name -> 1
                        else -> 2
                    }
                }.thenBy {
                    val name = it.name.lowercase(Locale.ROOT)
                    when {
                        "network" in name -> 1
                        else -> 0
                    }
                }.thenBy { it.locale.toLanguageTag() }
                    .thenBy { it.name }
            )
            .map {
                TtsVoiceOption(
                    name = it.name,
                    label = buildVoiceLabel(it),
                )
            }

        tts?.shutdown()
        cont.resume(filtered)
    }

    cont.invokeOnCancellation {
        tts?.shutdown()
    }
}

private fun buildVoiceLabel(voice: Voice): String {
    val name = voice.name.lowercase(Locale.ROOT)
    val gender = when {
        "male" in name || "mascul" in name -> "Male"
        "female" in name || "fem" in name -> "Female"
        else -> "Voice"
    }
    val quality = when {
        "studio" in name -> "Studio"
        "premium" in name -> "Premium"
        "neural" in name || "wavenet" in name -> "Neural"
        else -> null
    }
    val localeLabel = voice.locale.getDisplayName(Locale.getDefault())
    return buildString {
        append(gender)
        quality?.let {
            append(" ")
            append(it)
        }
        append(" · ")
        append(localeLabel.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
        })
        if (voice.isNetworkConnectionRequired) {
            append(" · Network")
        }
    }
}
