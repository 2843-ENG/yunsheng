package com.cloudsound.music.data

/** WebDAV 连接配置。密码目前以明文保存在应用私有 DataStore 中。 */
data class WebDavConfig(
    val serverUrl: String,
    val username: String = "",
    val password: String = ""
) {
    val isAnonymous: Boolean get() = username.isBlank()
}

/** WebDAV 目录中的一项（文件或文件夹）。 */
data class DavEntry(
    val name: String,
    val url: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = -1L,
    val lastModified: Long = 0L,
    val mimeType: String? = null,
    val isAudio: Boolean = false
)

class WebDavException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class ImportResult(val added: Int, val duplicated: Int, val total: Int) {
    val summary: String
        get() = when {
            total == 0 -> "没有找到可导入的音乐文件"
            added == 0 -> "已全部在库中（重复 $duplicated 首）"
            duplicated == 0 -> "已导入 $added 首"
            else -> "已导入 $added 首，跳过重复 $duplicated 首"
        }
}

object AudioFormats {
    private val extensions = setOf(
        "mp3", "flac", "m4a", "aac", "wav", "ogg", "oga", "opus",
        "wma", "ape", "aiff", "aif", "alac", "mka", "dsf", "dff", "mpc", "wv"
    )

    fun isAudio(fileName: String): Boolean =
        extensions.contains(fileName.substringAfterLast('.', "").lowercase())
}

object TrackMeta {
    /** 从文件名推断标题与艺术家：`01. 周杰伦 - 晴天.flac` -> (晴天, 周杰伦)。 */
    fun parse(fileName: String): Pair<String, String?> {
        var base = fileName.substringBeforeLast('.', fileName).trim()
        base = base.replace('_', ' ').replace(Regex("^\\d{1,3}[\\s.\\-]+"), "").trim()
        if (base.isEmpty()) base = fileName
        val separator = base.indexOf(" - ")
        return if (separator > 0) {
            base.substring(separator + 3).trim() to base.substring(0, separator).trim()
        } else {
            base to null
        }
    }
}
