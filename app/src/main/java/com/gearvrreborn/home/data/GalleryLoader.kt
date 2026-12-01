package com.gearvrreborn.home.data

import android.content.ContentResolver
import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size

/** One media row from MediaStore. */
class GalleryItem(
    val uri: Uri,
    val name: String,
    val isVideo: Boolean,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    /** True when the file lives in app storage because the user imported it. */
    val imported: Boolean = false
)

/** Reads images and videos from MediaStore and decodes thumbnails. */
class GalleryLoader(private val resolver: ContentResolver) {

    companion object {
        const val MODE_IMAGES = 0
        const val MODE_VIDEOS = 1
        private const val LIMIT = 150
    }

    fun load(mode: Int): List<GalleryItem> {
        return if (mode == MODE_VIDEOS) loadVideos() else loadImages()
    }

    private fun loadImages(): List<GalleryItem> {
        val out = ArrayList<GalleryItem>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT
        )
        runCatching {
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val wCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                while (cursor.moveToNext() && out.size < LIMIT) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id
                    )
                    out.add(
                        GalleryItem(
                            uri = uri,
                            name = cursor.getString(nameCol) ?: "Image",
                            isVideo = false,
                            width = if (wCol >= 0) cursor.getInt(wCol) else 0,
                            height = if (hCol >= 0) cursor.getInt(hCol) else 0,
                            durationMs = 0L
                        )
                    )
                }
            }
        }
        return out
    }

    private fun loadVideos(): List<GalleryItem> {
        val out = ArrayList<GalleryItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DURATION
        )
        runCatching {
            resolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val wCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val dCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                while (cursor.moveToNext() && out.size < LIMIT) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id
                    )
                    out.add(
                        GalleryItem(
                            uri = uri,
                            name = cursor.getString(nameCol) ?: "Video",
                            isVideo = true,
                            width = if (wCol >= 0) cursor.getInt(wCol) else 0,
                            height = if (hCol >= 0) cursor.getInt(hCol) else 0,
                            durationMs = if (dCol >= 0) cursor.getLong(dCol) else 0L
                        )
                    )
                }
            }
        }
        return out
    }

    fun thumbnail(item: GalleryItem, sizePx: Int): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= 29) {
            resolver.loadThumbnail(item.uri, Size(sizePx, sizePx), null)
        } else {
            decodeSampled(item.uri, sizePx)
        }
    }.getOrNull()

    fun fullImage(item: GalleryItem, maxDim: Int): Bitmap? = runCatching {
        decodeSampled(item.uri, maxDim)
    }.getOrNull()

    private fun decodeSampled(uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        var w = bounds.outWidth
        var h = bounds.outHeight
        while (w / 2 >= maxDim || h / 2 >= maxDim) {
            w /= 2; h /= 2; sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }
}
