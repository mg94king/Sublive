package com.example.sublive

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.util.concurrent.LinkedBlockingQueue
import kotlin.math.sqrt

/**
 * Audio chunks in -> language detection -> speech-to-text (Vosk, offline)
 * -> translation to Persian (ML Kit, offline) -> subtitle callback.
 */
class Engine(
    private val ctx: Context,
    private val langs: List<Lang>,
    private val onStatus: (String) -> Unit,
    private val onSubtitle: (fa: String, source: String, lang: Lang) -> Unit
) {
    companion object {
        const val RATE = 16000
        private const val SPEECH_RMS = 200.0
        private const val DETECT_SPEECH_SEC = 5
        private const val DETECT_MAX_SEC = 15
        private const val UNLOCK_SILENCE_SEC = 25
        private const val MIN_SCORE = 1.5
    }

    private val queue = LinkedBlockingQueue<ShortArray>()
    @Volatile private var ready = false
    @Volatile private var alive = true
    private var thread: Thread? = null

    private val translators = HashMap<String, Translator>()

    private var locked: Lang? = null
    private var model: Model? = null
    private var rec: Recognizer? = null

    private val detectBuf = ArrayList<ShortArray>()
    private var detectSpeech = 0
    private var detectTotal = 0
    private var silence = 0
    private var lastPartial = ""
    private var lastPartialAt = 0L

    fun start() {
        thread = Thread { loop() }.also { it.start() }
    }

    fun feed(buf: ShortArray, n: Int) {
        if (ready && alive) queue.offer(buf.copyOf(n))
    }

    fun stop() {
        alive = false
        thread?.interrupt()
    }

    private fun loop() {
        try {
            prepare()
        } catch (e: Throwable) {
            if (alive) onStatus("خطا در آماده‌سازی: ${e.message}")
            return
        }
        while (alive) {
            val chunk = try {
                queue.take()
            } catch (e: InterruptedException) {
                break
            }
            try {
                process(chunk)
            } catch (e: Throwable) {
                if (alive) onStatus("خطا: ${e.message}")
            }
        }
        cleanup()
    }

    private fun prepare() {
        for (l in langs) {
            if (!alive) return
            if (!ModelManager.isReady(ctx, l)) {
                onStatus("دانلود مدل ${l.name}: 0%")
                ModelManager.download(ctx, l) { p -> onStatus("دانلود مدل ${l.name}: $p%") }
            }
        }
        for (l in langs) {
            if (!alive) return
            onStatus("آماده‌سازی ترجمه ${l.name}...")
            val tr = Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(l.code)
                    .setTargetLanguage(Langs.TARGET)
                    .build()
            )
            Tasks.await(tr.downloadModelIfNeeded(DownloadConditions.Builder().build()))
            translators[l.code] = tr
        }
        ready = true
        onStatus("آماده! یه ویدیو پخش کن...")
    }

    private fun process(chunk: ShortArray) {
        val speech = rms(chunk) > SPEECH_RMS
        if (speech) silence = 0 else silence += chunk.size

        val current = locked
        if (current == null) {
            // still looking for the language
            if (speech || detectBuf.isNotEmpty()) {
                detectBuf.add(chunk)
                detectTotal += chunk.size
                if (speech) detectSpeech += chunk.size
            }
            if (detectSpeech >= DETECT_SPEECH_SEC * RATE) {
                detect()
            } else if (detectTotal > DETECT_MAX_SEC * RATE) {
                detectBuf.clear(); detectSpeech = 0; detectTotal = 0
            }
            return
        }

        val r = rec ?: return
        if (r.acceptWaveForm(chunk, chunk.size)) {
            val text = JSONObject(r.result).optString("text")
            lastPartial = ""
            if (text.isNotBlank()) emit(text, current)
        } else {
            val p = JSONObject(r.partialResult).optString("partial")
            val now = System.currentTimeMillis()
            // only translate partial text when we are not behind
            if (p.isNotBlank() && p != lastPartial && p.split(" ").size >= 3 &&
                now - lastPartialAt > 800 && queue.size < 3
            ) {
                lastPartial = p
                lastPartialAt = now
                emit(p, current)
            }
        }

        if (silence > UNLOCK_SILENCE_SEC * RATE) unlock()
    }

    private fun detect() {
        val samples = concat(detectBuf)
        detectBuf.clear(); detectSpeech = 0; detectTotal = 0
        onStatus("در حال تشخیص زبان...")

        var bestLang: Lang? = null
        var bestModel: Model? = null
        var bestScore = 0.0
        var bestText = ""

        for (l in langs) {
            if (!alive) break
            var m: Model? = null
            try {
                m = Model(ModelManager.dir(ctx, l).absolutePath)
                val (text, score) = decodeAll(m, samples)
                if (score > bestScore) {
                    bestModel?.close()
                    bestModel = m
                    bestLang = l
                    bestScore = score
                    bestText = text
                    m = null
                }
            } catch (_: Throwable) {
            } finally {
                m?.close()
            }
        }

        val winner = bestLang
        val winnerModel = bestModel
        if (winner == null || winnerModel == null || bestScore < MIN_SCORE || bestText.isBlank()) {
            winnerModel?.close()
            onStatus("")
            return
        }
        locked = winner
        model = winnerModel
        rec = Recognizer(winnerModel, RATE.toFloat())
        silence = 0
        lastPartial = ""
        emit(bestText, winner)
    }

    /** Runs a full offline decode; returns the text and a confidence score. */
    private fun decodeAll(m: Model, s: ShortArray): Pair<String, Double> {
        val r = Recognizer(m, RATE.toFloat())
        try {
            r.setWords(true)
            val texts = ArrayList<String>()
            var score = 0.0

            fun take(json: String) {
                val o = JSONObject(json)
                val t = o.optString("text")
                if (t.isNotBlank()) texts.add(t)
                val arr = o.optJSONArray("result")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val c = arr.getJSONObject(i).optDouble("conf", 0.0)
                        score += c * c
                    }
                }
            }

            var i = 0
            while (i < s.size) {
                val len = minOf(4000, s.size - i)
                if (r.acceptWaveForm(s.copyOfRange(i, i + len), len)) take(r.result)
                i += len
            }
            take(r.finalResult)
            return texts.joinToString(" ") to score
        } finally {
            r.close()
        }
    }

    private fun emit(text: String, l: Lang) {
        val tr = translators[l.code] ?: return
        val fa = Tasks.await(tr.translate(text))
        onSubtitle(fa, text, l)
    }

    private fun unlock() {
        rec?.close(); rec = null
        model?.close(); model = null
        locked = null
        silence = 0
        onStatus("")
    }

    private fun cleanup() {
        rec?.close(); rec = null
        model?.close(); model = null
        translators.values.forEach { it.close() }
        translators.clear()
    }

    private fun rms(buf: ShortArray): Double {
        var sum = 0.0
        for (v in buf) sum += v * v.toDouble()
        return sqrt(sum / buf.size)
    }

    private fun concat(parts: List<ShortArray>): ShortArray {
        val out = ShortArray(parts.sumOf { it.size })
        var pos = 0
        for (p in parts) {
            System.arraycopy(p, 0, out, pos, p.size)
            pos += p.size
        }
        return out
    }
}
