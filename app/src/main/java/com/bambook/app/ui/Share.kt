package com.bambook.app.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.bambook.app.data.Book
import com.bambook.app.formats.BookFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Shares the original book file. It is copied to the cache so any app can read it. */
suspend fun shareBook(context: Context, book: Book, chooserTitle: String, failText: String) {
    val uri: Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
            val out = File(dir, BookFormat.shareName(book.fileName, BookFormat.valueOf(book.format)))
            context.contentResolver.openInputStream(Uri.parse(book.uri))!!.use { i -> out.outputStream().use { i.copyTo(it) } }
            FileProvider.getUriForFile(context, context.packageName + ".files", out)
        }.getOrNull()
    }
    if (uri == null) {
        Toast.makeText(context, failText, Toast.LENGTH_SHORT).show()
        return
    }
    val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, book.title)
        clipData = ClipData.newRawUri(book.title, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
