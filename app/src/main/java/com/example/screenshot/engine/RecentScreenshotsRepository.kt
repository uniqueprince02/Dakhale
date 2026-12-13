package com.example.screenshot.engine

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.example.screenshot.model.RecentScreenshotItem
import com.example.service.DeviceDocumentScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RecentScreenshotsRepository(private val context: Context) {

    fun hasFolderAccess(): Boolean = DeviceDocumentScanner(context).hasStoragePermission()

    suspend fun loadRecentScreenshots(limit: Int = 12): List<RecentScreenshotItem> =
        withContext(Dispatchers.IO) {
            if (!hasFolderAccess()) return@withContext emptyList()
            val results = mutableListOf<RecentScreenshotItem>()
            val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val relativeCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.RELATIVE_PATH
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.DATA
            }
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.WIDTH,
                MediaStore.Images.Media.HEIGHT,
                relativeCol
            )
            val selection = "$relativeCol LIKE ?"
            val selectionArgs = arrayOf("%Screenshots%")
            val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

            runCatching {
                context.contentResolver.query(
                    collection,
                    projection,
                    selection,
                    selectionArgs,
                    sortOrder
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                    val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                    val dateCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                    val wCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                    val hCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)

                    while (cursor.moveToNext() && results.size < limit) {
                        val id = cursor.getLong(idCol)
                        val contentUri = ContentUris.withAppendedId(collection, id)
                        val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "Screenshot.png" else "Screenshot.png"
                        val added = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                        val w = if (wCol >= 0) cursor.getInt(wCol) else 0
                        val h = if (hCol >= 0) cursor.getInt(hCol) else 0
                        results.add(
                            RecentScreenshotItem(
                                uriString = contentUri.toString(),
                                displayName = name,
                                dateAddedSec = added,
                                widthPx = w,
                                heightPx = h
                            )
                        )
                    }
                }
            }
            results
        }
}
