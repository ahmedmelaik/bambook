package com.bambook.app.ui

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Hands a picture to another app. */
suspend fun sharePicture(context: Context, b: Bitmap, name: String) {
    val uri = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(context.cacheDir, "share").apply { mkdirs() }.resolve("$name.png")
            f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            FileProvider.getUriForFile(context, context.packageName + ".files", f)
        }.getOrNull()
    } ?: return
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri("Pickbook", uri)
    runCatching { context.startActivity(Intent.createChooser(send, null)) }
}

/** Puts a picture in Pictures/Pickbook. Android 10 and later only. */
suspend fun savePicture(context: Context, b: Bitmap): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val v = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "Pickbook-${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Pickbook")
        }
        val u = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
        context.contentResolver.openOutputStream(u)!!.use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.getOrDefault(false)
}
