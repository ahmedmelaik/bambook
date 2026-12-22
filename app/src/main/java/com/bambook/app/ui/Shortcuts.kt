package com.bambook.app.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.bambook.app.MainActivity
import com.bambook.app.R
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.widget.ContinueWidget

/** What a long press on the app's icon offers. Set from the app itself, so the words follow its own language. */
fun setShortcuts(context: Context, s: Strings) {
    fun make(id: String, label: String, icon: Int) = ShortcutInfoCompat.Builder(context, id).setShortLabel(label).setLongLabel(label)
        .setIcon(IconCompat.createWithResource(context, icon))
        .setIntent(
            Intent(context, MainActivity::class.java).setAction(ContinueWidget.ACTION).putExtra(ContinueWidget.TARGET, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        ).build()
    runCatching {
        ShortcutManagerCompat.setDynamicShortcuts(
            context,
            listOf(
                make("continue", s.t("تابع القراءة", "Keep reading"), R.drawable.ic_short_read),
                make("listen", s.t("تابع الاستماع", "Keep listening"), R.drawable.ic_short_listen),
                make("random", s.t("كتاب عشوائي", "A random book"), R.drawable.ic_short_random),
            ),
        )
    }
}
