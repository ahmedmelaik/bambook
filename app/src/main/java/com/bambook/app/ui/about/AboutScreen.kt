package com.bambook.app.ui.about

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.navigation.NavController
import com.bambook.app.Edition
import com.bambook.app.Publish
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.library.EditScaffold
import com.bambook.app.ui.theme.Bam

internal fun open(context: Context, link: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun version(context: Context) = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

/** Google Play's own app when it is there, else its web page. */
private fun rate(context: Context) = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${Publish.PLAY_ID}")))
} catch (_: ActivityNotFoundException) { open(context, Publish.PLAY_PAGE) }

/** A new e-mail that already says which phone and which version it is about. */
private fun write(context: Context, s: Strings) {
    val about = "Pickbook ${version(context)}${if (Edition.PERSONAL) " (full)" else ""} • Android ${Build.VERSION.RELEASE} • ${Build.MANUFACTURER} ${Build.MODEL}"
    val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_EMAIL, arrayOf(Publish.EMAIL)).putExtra(Intent.EXTRA_SUBJECT, "Pickbook").putExtra(Intent.EXTRA_TEXT, "\n\n—\n$about")
    if (runCatching { context.startActivity(mail) }.isFailure) Toast.makeText(context, s.t("اكتب إلينا على ${Publish.EMAIL}", "Write to us at ${Publish.EMAIL}"), Toast.LENGTH_LONG).show()
}

/** The app's own page: its version, and everything a reader or a store may ask about it. */
@Composable
fun AboutScreen(nav: NavController) {
    val s = LocalStrings.current
    val context = LocalContext.current
    EditScaffold(s.t("عن Pickbook", "About Pickbook"), onBack = { nav.popBackStack() }) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val icon = remember { context.packageManager.getApplicationIcon(context.packageName).toBitmap(216, 216).asImageBitmap() }
            Image(icon, null, Modifier.size(82.dp).clip(RoundedCornerShape(24.dp)))
            Text("Pickbook", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 10.dp))
            Text(s.t("الإصدار ${version(context)}", "Version ${version(context)}"), color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            Text(
                s.t("مكتبتك للكتب المقروءة والمسموعة.", "Your library for books you read and listen to."), color = Bam.Muted, style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
            )
        }
        Line(Icons.Rounded.NewReleases, s.t("الجديد", "What's new")) { nav.navigate(Routes.about(AboutPage.NEWS)) }
        Line(Icons.Rounded.Star, s.t("قيّم التطبيق على Google Play", "Rate on Google Play")) { rate(context) }
        Line(Icons.Rounded.Share, s.t("شارك Pickbook", "Share Pickbook")) {
            val text = s.t("أقرأ كتبي وأستمع إليها في Pickbook", "I read and listen to my books in Pickbook") + "\n" + Publish.PLAY_PAGE
            runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)) }
        }
        Line(Icons.Rounded.Mail, s.t("تواصل معنا", "Contact us"), Publish.EMAIL) { write(context, s) }
        Line(Icons.Rounded.Shield, s.t("سياسة الخصوصية", "Privacy policy")) { nav.navigate(Routes.about(AboutPage.PRIVACY)) }
        Line(Icons.Rounded.Gavel, s.t("شروط الاستخدام", "Terms of use")) { nav.navigate(Routes.about(AboutPage.TERMS)) }
        Line(Icons.Rounded.Code, s.t("تراخيص البرمجيات", "Open-source licences")) { nav.navigate(Routes.about(AboutPage.LICENCES)) }
        Line(Icons.Rounded.Public, s.t("المصادر والشكر", "Sources and credits")) { nav.navigate(Routes.about(AboutPage.CREDITS)) }
        Text("© ${Publish.POLICY_YEAR} ${Publish.OWNER}", color = Bam.Muted, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

@Composable
private fun Line(icon: ImageVector, title: String, note: String = "", onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(20.dp), 4.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = Bam.Coral, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (note.isNotEmpty()) Text(note, color = Bam.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A heading and its words on one card; the shape of every page below. */
@Composable
internal fun Note(title: String, body: String, link: String = "", onClick: (() -> Unit)? = null) {
    val context = LocalContext.current
    val act = onClick ?: if (link.isEmpty()) null else ({ open(context, link) })
    Box(Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(20.dp), 4.dp).then(if (act != null) Modifier.clickable(onClick = act) else Modifier).padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (body.isNotEmpty()) Text(body, style = MaterialTheme.typography.bodyMedium, color = Bam.Ink.copy(alpha = 0.8f))
        }
    }
}
