package dev.aze.app

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import dev.aze.model.CatalogModel
import java.io.File
import java.security.MessageDigest

/** Where a download stands. [percent] is only meaningful while [DOWNLOADING]. */
data class ModelState(val kind: Kind, val percent: Int = 0) {
    enum class Kind { ABSENT, DOWNLOADING, WAITING, DOWNLOADED, FAILED, INSTALLED }
}

/**
 * Model files. Android's download manager fetches them, so downloads continue in the background
 * and resume after a lost connection. A file is only used once its checksum has matched.
 */
class ModelStore(private val context: Context) {
    private val downloads = context.getSystemService(DownloadManager::class.java)
    private val prefs = context.getSharedPreferences("models", Context.MODE_PRIVATE)
    val imported = File(context.filesDir, "models/model.litertlm")

    private fun folder() = context.getExternalFilesDir("models")
    fun file(model: CatalogModel): File? = folder()?.let { File(it, "${model.id}.litertlm") }
    private fun part(model: CatalogModel): File? = folder()?.let { File(it, "${model.id}.part") }

    fun state(model: CatalogModel): ModelState {
        if (file(model)?.exists() == true) return ModelState(ModelState.Kind.INSTALLED)
        val id = prefs.getLong(model.id, -1)
        if (id < 0) return ModelState(ModelState.Kind.ABSENT)
        downloads.query(DownloadManager.Query().setFilterById(id)).use { row ->
            // Cancelled from the notification.
            if (!row.moveToFirst()) return ModelState(ModelState.Kind.ABSENT)
            fun long(column: String) = row.getLong(row.getColumnIndexOrThrow(column))
            val done = long(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val percent = (done * 100 / model.bytes).toInt().coerceIn(0, 100)
            return when (long(DownloadManager.COLUMN_STATUS).toInt()) {
                DownloadManager.STATUS_SUCCESSFUL -> ModelState(ModelState.Kind.DOWNLOADED, 100)
                DownloadManager.STATUS_FAILED -> ModelState(ModelState.Kind.FAILED)
                DownloadManager.STATUS_RUNNING -> ModelState(ModelState.Kind.DOWNLOADING, percent)
                else -> ModelState(ModelState.Kind.WAITING, percent)
            }
        }
    }

    fun start(model: CatalogModel, mobileData: Boolean) {
        cancel(model)
        val target = checkNotNull(part(model)) { "storage is not available" }
        check(target.parentFile!!.usableSpace > model.bytes + 500_000_000L) { "phone me jagah kam hai" }
        val request = DownloadManager.Request(Uri.parse(model.url))
            .setTitle("Aze: ${model.name}")
            .setDestinationUri(Uri.fromFile(target))
            .setAllowedOverMetered(mobileData)
            .setAllowedOverRoaming(false)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        prefs.edit().putLong(model.id, downloads.enqueue(request)).apply()
    }

    /** Stops a download and removes what was fetched. */
    fun cancel(model: CatalogModel) {
        val id = prefs.getLong(model.id, -1)
        if (id >= 0) downloads.remove(id)
        prefs.edit().remove(model.id).apply()
        part(model)?.delete()
    }

    /** Checks a finished download and puts it in place. Slow: call off the main thread. */
    fun install(model: CatalogModel) {
        val part = checkNotNull(part(model)) { "storage is not available" }
        val digest = MessageDigest.getInstance("SHA-256")
        part.inputStream().use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (actual != model.sha256) {
            cancel(model)
            error("file kharab thi (checksum match nahi hua). Dobara download karein.")
        }
        // Renamed before the record is cleared, because removing the record deletes the file it points to.
        check(part.renameTo(file(model)!!)) { "could not save the model" }
        cancel(model)
    }

    fun delete(model: CatalogModel) {
        cancel(model)
        file(model)?.delete()
    }
}
