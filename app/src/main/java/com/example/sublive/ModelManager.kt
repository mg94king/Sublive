package com.example.sublive

import android.content.Context
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/** Downloads and unpacks the offline speech models (once per language). */
object ModelManager {

    fun dir(ctx: Context, l: Lang) = File(ctx.filesDir, "models/${l.code}")

    fun isReady(ctx: Context, l: Lang) = File(dir(ctx, l), ".done").exists()

    private class CountingStream(input: InputStream) : FilterInputStream(input) {
        var count = 0L
        override fun read(): Int {
            val b = super.read()
            if (b >= 0) count++
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) count += n
            return n
        }
    }

    fun download(ctx: Context, l: Lang, onProgress: (Int) -> Unit) {
        val target = dir(ctx, l)
        target.deleteRecursively()
        target.mkdirs()
        try {
            val conn = URL(l.modelUrl).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.instanceFollowRedirects = true
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong
            val counting = CountingStream(BufferedInputStream(conn.inputStream))
            val base = target.canonicalPath
            var lastPct = -1

            ZipInputStream(counting).use { zin ->
                var e = zin.nextEntry
                while (e != null) {
                    // strip the top-level folder of the zip
                    val name = e.name.substringAfter('/', "")
                    if (name.isNotEmpty()) {
                        val out = File(target, name)
                        if (!out.canonicalPath.startsWith(base)) throw IOException("bad zip")
                        if (e.isDirectory) {
                            out.mkdirs()
                        } else {
                            out.parentFile?.mkdirs()
                            FileOutputStream(out).use { zin.copyTo(it) }
                        }
                    }
                    if (total > 0) {
                        val p = (counting.count * 100 / total).toInt().coerceIn(0, 100)
                        if (p != lastPct) {
                            lastPct = p
                            onProgress(p)
                        }
                    }
                    e = zin.nextEntry
                }
            }
            File(target, ".done").writeText("ok")
        } catch (t: Throwable) {
            target.deleteRecursively()
            throw t
        }
    }
}
