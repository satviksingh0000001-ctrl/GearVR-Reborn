package com.gearvrreborn.home.data

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File

/**
 * How a photo or video should be shown in VR.
 *
 * FLAT  – ordinary 2D media on a floating screen.
 * PANO  – equirectangular 360, mapped onto a sphere around the viewer.
 * SBS   – side-by-side stereo, left half to the left eye, right half to the right.
 * OU    – over-under stereo, top half to the left eye, bottom half to the right.
 */
enum class MediaMode(val label: String) {
    FLAT("Flat"),
    PANO("360"),
    SBS("SBS"),
    OU("Over-under");

    fun next(): MediaMode = when (this) {
        FLAT -> PANO
        PANO -> SBS
        SBS -> OU
        OU -> FLAT
    }

    companion object {
        /** Guess from the file name first, then from the aspect ratio. */
        fun guess(name: String, width: Int, height: Int): MediaMode {
            val n = name.lowercase()
            val has = { term: String -> n.contains(term) }
            if (has("_ou") || has("overunder") || has("over-under") || has("_tb") ||
                has("topbottom") || has("top-bottom")
            ) return OU
            if (has("_sbs") || has("sidebyside") || has("side-by-side") || has("_lr") ||
                has("stereo") || has("_3d")
            ) return SBS
            if (has("360") || has("equirect") || has("panorama") || has("pano") ||
                has("vr180")
            ) return PANO
            if (width > 0 && height > 0) {
                val aspect = width.toFloat() / height.toFloat()
                if (aspect >= 1.9f && aspect <= 2.2f) return PANO
            }
            return FLAT
        }
    }
}

/**
 * Photos and videos the user brought in through the system file picker.
 *
 * Files are copied into the app's own external files directory, so they keep
 * working without storage permissions or the original document provider.
 */
object ImportStore {

    private const val PREFS = "gear_imports"
    private const val KEY = "entries"
    private const val DIR = "imports"

    @Volatile
    var version: Int = 0
        private set

    private fun dir(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, DIR).apply { mkdirs() }

    private fun entries(context: Context): MutableList<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "") ?: ""
        return raw.split("\n").filter { it.isNotBlank() }.toMutableList()
    }

    private fun save(context: Context, list: List<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, list.joinToString("\n")).apply()
        version++
    }

    fun items(context: Context): List<GalleryItem> {
        val out = ArrayList<GalleryItem>()
        for (line in entries(context)) {
            val parts = line.split("|")
            if (parts.size < 2) continue
            val file = File(dir(context), parts[0])
            if (!file.exists()) continue
            val video = parts[1] == "1"
            var w = 0
            var h = 0
            var duration = 0L
            if (video) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(file.absolutePath)
                    w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                        ?.toIntOrNull() ?: 0
                    h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                        ?.toIntOrNull() ?: 0
                    duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                } catch (_: Throwable) {
                } finally {
                    runCatching { retriever.release() }
                }
            } else {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                w = opts.outWidth
                h = opts.outHeight
            }
            out.add(
                GalleryItem(
                    uri = Uri.fromFile(file),
                    name = file.name,
                    isVideo = video,
                    width = w,
                    height = h,
                    durationMs = duration,
                    imported = true
                )
            )
        }
        return out
    }

    /** Copies picked documents into app storage. Returns how many were copied. */
    fun add(context: Context, uris: List<Uri>): Int {
        if (uris.isEmpty()) return 0
        val list = entries(context)
        var copied = 0
        for (uri in uris) {
            val name = displayName(context, uri)
            val isVideo = name.substringAfterLast('.', "").lowercase() in
                setOf("mp4", "m4v", "webm", "mkv", "3gp", "mov", "avi")
            val target = uniqueFile(context, name)
            val ok = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output, 1 shl 16) }
                } != null
            }.getOrDefault(false)
            if (ok) {
                list.add("${target.name}|${if (isVideo) 1 else 0}")
                copied++
            }
        }
        if (copied > 0) save(context, list)
        return copied
    }

    fun removeAll(context: Context) {
        for (line in entries(context)) {
            val name = line.split("|").firstOrNull() ?: continue
            runCatching { File(dir(context), name).delete() }
        }
        save(context, emptyList())
    }

    private fun uniqueFile(context: Context, name: String): File {
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "import" }
        val base = safe.substringBeforeLast('.', safe)
        val ext = safe.substringAfterLast('.', "")
        var candidate = File(dir(context), safe)
        var i = 1
        while (candidate.exists()) {
            val suffix = if (ext.isEmpty()) "" else ".$ext"
            candidate = File(dir(context), "${base}_$i$suffix")
            i++
        }
        return candidate
    }

    private fun displayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) {
                    val name = c.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "import"
    }
}
