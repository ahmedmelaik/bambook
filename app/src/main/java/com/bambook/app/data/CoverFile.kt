package com.bambook.app.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File

/** Copies a chosen picture to [out]. False, and nothing left behind, when it cannot be read or is no picture. */
internal fun copyPicture(context: Context, image: Uri, out: File): Boolean {
    out.parentFile?.mkdirs()
    val ok = runCatching {
        context.contentResolver.openInputStream(image)!!.use { input -> out.outputStream().use { input.copyTo(it) } }
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(out.path, size)
        size.outWidth > 0
    }.getOrDefault(false)
    if (!ok) out.delete()
    return ok
}
