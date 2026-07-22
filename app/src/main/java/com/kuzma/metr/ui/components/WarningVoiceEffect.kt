package com.kuzma.metr.ui.components

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.audiofx.LoudnessEnhancer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.kuzma.metr.R
import java.io.File
import java.util.Locale
import kotlin.random.Random

@Composable
fun WarningVoiceEffect(
    warningEventId: Int,
    previewEventId: Int = 0,
    enabled: Boolean,
    volume: Float,
    languageTag: String?,
    voiceName: String?,
    censoredMode: Boolean,
    onSpeakingChanged: (Boolean) -> Unit,
    onPresentationSelected: (PhraseChoice) -> Unit,
) {
    val context = LocalContext.current
    val player = remember(context) { WarningVoicePlayer(context) }
    val previewPhrase = stringResource(R.string.voice_phrase_quiet)
    val allPhrases = listOf(
        PhraseChoice(stringResource(R.string.voice_phrase_quiet), WarningVisualStyle.Default),
        PhraseChoice(stringResource(R.string.voice_phrase_quiet_damn), WarningVisualStyle.Default),
        PhraseChoice(stringResource(R.string.voice_phrase_tires), WarningVisualStyle.Default),
        PhraseChoice(stringResource(R.string.voice_phrase_meatbag), WarningVisualStyle.Default),
        PhraseChoice(stringResource(R.string.voice_phrase_beast), WarningVisualStyle.Default),
        PhraseChoice(stringResource(R.string.voice_phrase_motherland), WarningVisualStyle.Default),
        PhraseChoice(stringResource(R.string.voice_phrase_spy), WarningVisualStyle.Default),
    )
    val censoredPhrases = listOf(
        PhraseChoice(stringResource(R.string.voice_phrase_quiet), WarningVisualStyle.Default),
        PhraseChoice(stringResource(R.string.voice_phrase_tires), WarningVisualStyle.Default),
        PhraseChoice(stringResource(R.string.voice_phrase_motherland), WarningVisualStyle.Default),
    )
    val currentEnabled = rememberUpdatedState(enabled)
    val currentVolume = rememberUpdatedState(volume)
    val currentLanguageTag = rememberUpdatedState(languageTag)
    val currentVoiceName = rememberUpdatedState(voiceName)
    val currentCensoredMode = rememberUpdatedState(censoredMode)
    val currentAllPhrases = rememberUpdatedState(allPhrases)
    val currentCensoredPhrases = rememberUpdatedState(censoredPhrases)
    val currentSpeakingChanged = rememberUpdatedState(onSpeakingChanged)
    val currentPresentationSelected = rememberUpdatedState(onPresentationSelected)

    LaunchedEffect(player) {
        player.onSpeakingChanged = { speaking ->
            currentSpeakingChanged.value(speaking)
        }
    }

    LaunchedEffect(player, languageTag, voiceName) {
        player.setLanguageTag(languageTag)
        player.setVoiceName(voiceName)
    }

    DisposableEffect(player) {
        onDispose {
            player.onSpeakingChanged = {}
            player.release()
        }
    }

    LaunchedEffect(warningEventId) {
        if (warningEventId > 0 && currentEnabled.value) {
            val phrase = (
                if (currentCensoredMode.value) {
                    currentCensoredPhrases.value
                } else {
                    currentAllPhrases.value
                }
                ).random(Random(System.currentTimeMillis() + warningEventId))
            currentPresentationSelected.value(phrase)
            player.setVolume(currentVolume.value)
            player.setLanguageTag(currentLanguageTag.value)
            player.setVoiceName(currentVoiceName.value)
            player.speakText(phrase.text)
        }
    }

    LaunchedEffect(previewEventId) {
        if (previewEventId > 0 && currentEnabled.value) {
            player.setVolume(currentVolume.value)
            player.setLanguageTag(currentLanguageTag.value)
            player.setVoiceName(currentVoiceName.value)
            player.speakPreviewText(previewPhrase)
        }
    }
}

private class WarningVoicePlayer(context: android.content.Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val tts = TextToSpeech(appContext, this)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var ready = false
    private var utteranceCount = 0
    private var volume = 1.0f
    private var languageTag: String? = null
    private var selectedVoiceName: String? = null
    private var pendingPhrase: String? = null
    private var activePlayer: MediaPlayer? = null
    private var activeEnhancer: LoudnessEnhancer? = null
    private var pendingPlayback: PlaybackRequest? = null
    var onSpeakingChanged: (Boolean) -> Unit = {}

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return

        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        val languageResult = tts.setLanguage(resolveTargetLocale())
        if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
            languageResult == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            tts.language = Locale.ENGLISH
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                val playback = pendingPlayback ?: return
                playSynthesizedFile(playback)
            }

            override fun onError(utteranceId: String?) {
                val playback = pendingPlayback
                playback?.file?.delete()
                pendingPlayback = null
                if (playback?.reportSpeaking == true) {
                    mainHandler.post { onSpeakingChanged(false) }
                }
            }
        })
        selectPreferredVoice()
        applyVoiceStyle()
        ready = true
        pendingPhrase?.let {
            speakInternal(it, reportSpeaking = true)
            pendingPhrase = null
        }
    }

    fun setVolume(value: Float) {
        volume = value.coerceIn(0f, 2f)
    }

    fun setVoiceName(value: String?) {
        selectedVoiceName = value
        if (ready) {
            selectPreferredVoice()
            applyVoiceStyle()
        }
    }

    fun setLanguageTag(value: String?) {
        languageTag = value
        if (ready) {
            val locale = resolveTargetLocale()
            val result = tts.setLanguage(locale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.language = Locale.ENGLISH
            }
            selectPreferredVoice()
        }
    }

    fun speakText(text: String) {
        utteranceCount += 1
        if (!ready) {
            pendingPhrase = text
            return
        }
        speakInternal(text, reportSpeaking = true)
    }

    fun speakPreviewText(text: String) {
        utteranceCount += 1
        if (!ready) {
            pendingPhrase = text
            return
        }
        speakInternal(text, reportSpeaking = false)
    }

    private fun speakInternal(text: String, reportSpeaking: Boolean) {
        stopPlayback()
        tts.stop()
        if (reportSpeaking) {
            mainHandler.post { onSpeakingChanged(true) }
        }

        val utteranceId = "warning-${System.currentTimeMillis()}"
        val outFile = File(appContext.cacheDir, "$utteranceId.wav")
        pendingPlayback = PlaybackRequest(
            file = outFile,
            volume = volume,
            reportSpeaking = reportSpeaking,
        )
        val result = tts.synthesizeToFile(text, Bundle(), outFile, utteranceId)
        if (result != TextToSpeech.SUCCESS) {
            pendingPlayback = null
            outFile.delete()
            if (reportSpeaking) {
                mainHandler.post { onSpeakingChanged(false) }
            }
        }
    }

    private fun playSynthesizedFile(playback: PlaybackRequest) {
        stopPlayback()
        val mediaPlayer = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            setDataSource(playback.file.absolutePath)
            prepare()
        }
        val normalizedVolume = playback.volume.coerceIn(0f, 2f)
        val baseVolume = if (normalizedVolume <= 1f) {
            normalizedVolume * normalizedVolume
        } else {
            1f
        }
        mediaPlayer.setVolume(baseVolume, baseVolume)

        val enhancer = if (normalizedVolume > 1.0f) {
            LoudnessEnhancer(mediaPlayer.audioSessionId).apply {
                setTargetGain(((normalizedVolume - 1f) * 2400f).toInt())
                enabled = true
            }
        } else {
            null
        }

        activePlayer = mediaPlayer
        activeEnhancer = enhancer
        pendingPlayback = null
        mediaPlayer.setOnCompletionListener {
            playback.file.delete()
            stopPlayback()
            if (playback.reportSpeaking) {
                mainHandler.post { onSpeakingChanged(false) }
            }
        }
        mediaPlayer.start()
    }

    private fun selectPreferredVoice() {
        val voices = tts.voices ?: return
        val targetLocale = resolveTargetLocale()
        val preferred = voices.firstOrNull {
            selectedVoiceName != null &&
                it.name == selectedVoiceName &&
                it.locale.language == targetLocale.language
        } ?: voices
            .asSequence()
            .filter { it.locale.language == targetLocale.language }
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
                }
            )
            .firstOrNull()

        if (preferred != null) {
            tts.voice = preferred
        }
    }

    private fun applyVoiceStyle() {
        tts.setSpeechRate(1.08f)
        tts.setPitch(0.72f)
    }

    private fun resolveTargetLocale(): Locale {
        return languageTag?.let(Locale::forLanguageTag) ?: Locale.getDefault()
    }

    fun release() {
        onSpeakingChanged(false)
        stopPlayback()
        tts.stop()
        tts.shutdown()
    }

    private fun stopPlayback() {
        activeEnhancer?.release()
        activeEnhancer = null
        activePlayer?.stop()
        activePlayer?.release()
        activePlayer = null
    }

    private data class PlaybackRequest(
        val file: File,
        val volume: Float,
        val reportSpeaking: Boolean,
    )
}

data class PhraseChoice(
    val text: String,
    val visualStyle: WarningVisualStyle,
)
