package com.tickit.app.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.tickit.app.data.MergeSummary
import com.tickit.app.data.TodoRepository
import java.io.File

/**
 * Backup way to swap lists: send a file with Quick Share / Bluetooth / email,
 * then open it on the other phone with "Import from file".
 */
object FileShare {
    fun shareIntent(context: Context, repo: TodoRepository): Intent {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "tickit-tasks.json")
        file.writeText(repo.exportJson())
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/json")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "My Tickit tasks")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, "Send tasks to another phone")
    }

    fun import(context: Context, repo: TodoRepository, uri: Uri): MergeSummary {
        val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
        return repo.mergeIn(repo.parse(text))
    }
}
