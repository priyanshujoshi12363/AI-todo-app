package com.example.voicetodo.schedule

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.voicetodo.schedule.TimetableGrid.Word
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max

/** Reads a timetable from a PDF or a photo, entirely on the phone. */
object TimetableReader {
    suspend fun read(context: Context, uri: Uri): TimetableGrid.Result = withContext(Dispatchers.IO) {
        val file = File.createTempFile("timetable", null, context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { i -> file.outputStream().use { i.copyTo(it) } }
                ?: throw TimetableGrid.Unreadable("Couldn't open that file.")
            val start = file.inputStream().use { s -> ByteArray(5).also { s.read(it) } }
            if (String(start, Charsets.US_ASCII).startsWith("%PDF")) pdf(context, file) else photo(file)
        } finally { file.delete() }
    }

    private fun pdf(context: Context, file: File): TimetableGrid.Result {
        var problem: Exception? = null
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
            for (i in 0 until minOf(pdf.pageCount, 5)) try {
                val bitmap = pdf.openPage(i).use { p ->
                    val scale = 2400f / max(p.width, p.height)
                    Bitmap.createBitmap((p.width * scale).toInt(), (p.height * scale).toInt(), Bitmap.Config.ARGB_8888)
                        .also { it.eraseColor(Color.WHITE); p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
                }
                // Text stored in the PDF is exact. A scanned PDF has none, so it's read like a photo.
                val words = runCatching { pdfWords(context, file, i, bitmap.width) }.getOrDefault(emptyList())
                return if (words.size >= 10) TimetableGrid.read(words, page(bitmap)) else recognise(bitmap)
            } catch (e: TimetableGrid.Unreadable) { problem = problem ?: e }
        }
        throw problem ?: TimetableGrid.Unreadable("That PDF is empty.")
    }

    private fun pdfWords(context: Context, file: File, index: Int, width: Int): List<Word> {
        PDFBoxResourceLoader.init(context.applicationContext)
        val out = mutableListOf<Word>()
        PDDocument.load(file).use { doc ->
            object : PDFTextStripper() {
                override fun writeString(text: String, positions: MutableList<TextPosition>) {
                    // Cells of neighbouring columns can arrive as one word, so split at every jump.
                    var part = mutableListOf<TextPosition>()
                    fun flush() {
                        val a = part.firstOrNull() ?: return; val b = part.last()
                        val s = width / a.pageWidth
                        val h = part.maxOf { it.heightDir } * 1.4f
                        out += Word(part.joinToString("") { it.unicode }, a.xDirAdj * s, (a.yDirAdj - h * .85f) * s, (b.xDirAdj + b.widthDirAdj) * s, (a.yDirAdj + h * .15f) * s)
                        part = mutableListOf()
                    }
                    for (p in positions) {
                        if (p.unicode.isNullOrBlank()) { flush(); continue }
                        part.lastOrNull()?.let { l ->
                            val h = max(l.heightDir, p.heightDir)
                            if (abs(l.yDirAdj - p.yDirAdj) > h * .4f || abs(p.xDirAdj - l.xDirAdj - l.widthDirAdj) > h * .7f) flush()
                        }
                        part += p
                    }
                    flush()
                }
            }.apply { sortByPosition = false; startPage = index + 1; endPage = index + 1 }.getText(doc)
        }
        return out
    }

    private fun photo(file: File): TimetableGrid.Result {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        if (size.outWidth <= 0) throw TimetableGrid.Unreadable("Choose a PDF or a photo.")
        var sample = 1
        while (max(size.outWidth, size.outHeight) / (sample * 2) >= 2400) sample *= 2
        val raw = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw TimetableGrid.Unreadable("Couldn't open that photo.")
        val turn = when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f; ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f
        }
        // Small screenshots read better enlarged.
        val grow = (2000f / max(raw.width, raw.height)).coerceIn(1f, 3f)
        return recognise(turned(raw, turn, grow))
    }

    private fun turned(b: Bitmap, degrees: Float, scale: Float = 1f): Bitmap =
        if (degrees == 0f && scale == 1f) b
        else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postScale(scale, scale); postRotate(degrees) }, true)

    private fun recognise(bitmap: Bitmap): TimetableGrid.Result {
        val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            var image = bitmap
            var text = Tasks.await(reader.process(InputImage.fromBitmap(image, 0)))
            // Straighten a tilted photo, or rows would run into each other.
            val angles = text.textBlocks.flatMap { it.lines }.filter { it.text.length > 4 }.map { it.angle }.sorted()
            val tilt = angles.getOrNull(angles.size / 2) ?: 0f
            if (abs(tilt) > .6f) { image = turned(image, -tilt); text = Tasks.await(reader.process(InputImage.fromBitmap(image, 0))) }
            val words = text.textBlocks.flatMap { it.lines }.flatMap { it.elements }.mapNotNull { e ->
                e.boundingBox?.let { Word(e.text, it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()) }
            }
            return TimetableGrid.read(words, page(image))
        } finally { reader.close() }
    }

    private fun page(b: Bitmap): TimetableGrid.Page {
        val w = b.width
        val px = IntArray(w * b.height).also { b.getPixels(it, 0, w, 0, 0, w, b.height) }
        return TimetableGrid.Page(w, b.height) { x, y -> px[y * w + x].let { (Color.red(it) * 3 + Color.green(it) * 6 + Color.blue(it)) / 10 } }
    }
}
