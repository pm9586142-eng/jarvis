package com.example.agent.live

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/** One-shot speech input for the Skydive overlay. Main thread only. */
class SkydiveMic(
private val context: Context,
private val onStatus: (String) -> Unit,
private val onText: (String) -> Unit
) {
var listening = false
private set
private var recognizer: SpeechRecognizer? = null

fun start() {
    if (!SpeechRecognizer.isRecognitionAvailable(context)) return onStatus("Speech recognition available nahi hai.")
    close()
    listening = true
    onStatus("Sun raha hoon…")
    recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
        setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                listening = false
                results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onText)
            }
            override fun onError(error: Int) {
                listening = false
                onStatus("Sunai nahi diya (code $error). MIC dobara dabaiye.")
            }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
        )
    }
}

fun close() {
    listening = false
    recognizer?.destroy()
    recognizer = null
}

}
