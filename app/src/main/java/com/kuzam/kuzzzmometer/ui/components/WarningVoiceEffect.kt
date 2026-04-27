package com.kuzam.kuzzzmometer.ui.components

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
import com.kuzam.kuzzzmometer.R
import java.io.File
import java.util.Locale
import kotlin.random.Random

@Composable
fun WarningVoiceEffect(
    warningEventId: Int,
    previewEventId: Int = 0,
    enabled: Boolean,
    volume: Float,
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
        PhraseChoice(stringResource(R.string.voice_phrase_motherland), WarningVisualStyle.Spy),
        PhraseChoice(stringResource(R.string.voice_phrase_spy), WarningVisualStyle.Spy),
    )
    val censoredPhrases = listOf(
        PhraseChoice(stringResource(R.string.voice_phrase_quiet), WarningVisualStyle.Default),
        PhraseChoice(stringResource(R.string.voice_phrase_tires), WarningVisualStyle.Default),
        PhraseChoice(stringResource(R.string.voice_phrase_motherland), WarningVisualStyle.Spy),
    )
    val currentEnabled = rememberUpdatedState(enabled)
    val currentVolume = rememberUpdatedState(volume)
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
            player.speakText(phrase.text)
        }
    }

    LaunchedEffect(previewEventId) {
        if (previewEventId > 0 && currentEnabled.value) {
            player.setVolume(currentVolume.value)
            player.speakText(previewPhrase)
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
    private var pendingPhrase: String? = null
    private var activePlayer: MediaPlayer? = null
    private var activeEnhancer: LoudnessEnhancer? = null
    private var pendingPlayback: PlaybackRequest? = null
    var onSpeakingChanged: (Boolean) -> Unit = {}

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return

        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        val languageResult = tts.setLanguage(Locale("ru", "RU"))
        if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
            languageResult == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            tts.language = Locale.getDefault()
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                val playback = pendingPlayback ?: return
                playSynthesizedFile(playback)
            }

            override fun onError(utteranceId: String?) {
                pendingPlayback?.file?.delete()
                pendingPlayback = null
                mainHandler.post { onSpeakingChanged(false) }
            }
        })
        selectPreferredVoice()
        tts.setSpeechRate(1.08f)
        tts.setPitch(0.72f)
        ready = true
        pendingPhrase?.let {
            speakInternal(it)
            pendingPhrase = null
        }
    }

    fun setVolume(value: Float) {
        volume = value.coerceIn(0f, 2f)
    }

    fun speakText(text: String) {
        utteranceCount += 1
        if (!ready) {
            pendingPhrase = text
            return
        }
        speakInternal(text)
    }

    private fun speakInternal(text: String) {
        stopPlayback()
        tts.stop()
        mainHandler.post { onSpeakingChanged(true) }

        val utteranceId = "warning-${System.currentTimeMillis()}"
        val outFile = File(appContext.cacheDir, "$utteranceId.wav")
        pendingPlayback = PlaybackRequest(
            file = outFile,
            volume = volume,
        )
        val result = tts.synthesizeToFile(text, Bundle(), outFile, utteranceId)
        if (result != TextToSpeech.SUCCESS) {
            pendingPlayback = null
            outFile.delete()
            mainHandler.post { onSpeakingChanged(false) }
        }
    }

    private fun playSynthesizedFile(playback: PlaybackRequest) {
        stopPlayback()
        val mediaPlayer = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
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
            mainHandler.post { onSpeakingChanged(false) }
        }
        mediaPlayer.start()
    }

    private fun selectPreferredVoice() {
        val voices = tts.voices ?: return
        val preferred = voices
            .asSequence()
            .filter { it.locale.language == "ru" }
            .sortedWith(
                compareBy<Voice> {
                    val name = it.name.lowercase(Locale.ROOT)
                    when {
                        "male" in name || "mascul" in name -> 0
                        "female" in name || "fem" in name -> 2
                        else -> 1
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
    )
}

data class PhraseChoice(
    val text: String,
    val visualStyle: WarningVisualStyle,
)
