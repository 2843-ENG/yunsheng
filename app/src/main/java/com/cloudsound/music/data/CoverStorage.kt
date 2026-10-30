package com.cloudsound.music.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.UUID

/**
 * 歌单封面图片存储管理。
 * 将系统 Photo Picker 返回的临时 Uri 拷贝到应用私有目录，
 * 避免权限过期或原文件被移动/删除导致的加载失败。
 */
object CoverStorage {

    fun saveImageToInternalStorage(context: Context, sourceUri: Uri): String? {
        return try {
            val dir = File(context.filesDir, "playlist_covers").apply {
                if (!exists()) mkdirs()
            }
            val fileName = "cover_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg"
            val destFile = File(dir, fileName)

            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            destFile.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun deleteFile(path: String?) {
        if (path.isNullOrBlank()) return
        try {
            val file = File(path)
            if (file.exists() && file.isFile) {
                file.delete()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
