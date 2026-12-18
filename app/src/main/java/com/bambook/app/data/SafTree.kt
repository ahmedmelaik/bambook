package com.bambook.app.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/** Fast listing of Storage Access Framework trees (much quicker than DocumentFile). */
data class SafEntry(val uri: Uri, val docId: String, val name: String, val mime: String, val size: Long) {
    val isDir get() = mime == DocumentsContract.Document.MIME_TYPE_DIR
    val ext get() = name.substringAfterLast('.', "").lowercase()
}

object SafTree {
    fun rootDocId(treeUri: Uri): String = DocumentsContract.getTreeDocumentId(treeUri)

    fun rootUri(treeUri: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId(treeUri))

    fun list(context: Context, treeUri: Uri, docId: String): List<SafEntry> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val out = mutableListOf<SafEntry>()
        runCatching {
            context.contentResolver.query(childrenUri, cols, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    out += SafEntry(
                        DocumentsContract.buildDocumentUriUsingTree(treeUri, id), id, name,
                        c.getString(2) ?: "", if (c.isNull(3)) 0 else c.getLong(3),
                    )
                }
            }
        }
        return out
    }

    fun walk(context: Context, treeUri: Uri, maxDepth: Int = 6, visit: (SafEntry) -> Unit) {
        fun rec(docId: String, depth: Int) {
            for (e in list(context, treeUri, docId)) {
                if (e.name.startsWith(".")) continue
                if (e.isDir) { if (depth < maxDepth) rec(e.docId, depth + 1) } else visit(e)
            }
        }
        rec(rootDocId(treeUri), 0)
    }

    fun displayName(context: Context, treeUri: Uri): String = nameOf(context, rootUri(treeUri))

    fun nameOf(context: Context, folderUri: Uri): String = runCatching {
        context.contentResolver.query(folderUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: folderUri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/') ?: "Folder"
}
