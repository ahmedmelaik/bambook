package com.bambook.app.ui.reader

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.bambook.app.formats.WebLinks
import com.bambook.app.ui.i18n.Strings

private val SCHEMES = setOf("http", "https", "mailto", "tel")

/** "www.example.com" that a book gives without "https://" looks like a file of its own. */
internal fun webAddress(name: String?): String? = name?.takeIf { it.startsWith("www.", true) }?.let { WebLinks.of(it) }

/** Hands a link the reader touched to the browser, the mail app or the dialler. Other kinds could start any app, so they stay shut. */
internal fun openLink(context: Context, s: Strings, address: String) {
    val uri = Uri.parse(webAddress(address) ?: address).normalizeScheme()
    if (uri.scheme !in SCHEMES) return
    runCatching { context.startActivity(Intent(if (uri.scheme == "tel") Intent.ACTION_DIAL else Intent.ACTION_VIEW, uri)) }
        .onFailure { Toast.makeText(context, s.t("لا يوجد تطبيق على هاتفك يفتح هذا الرابط", "No app on your phone can open this link"), Toast.LENGTH_LONG).show() }
}
