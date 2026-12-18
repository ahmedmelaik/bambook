package com.bambook.app.ui.audio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bambook.app.AppContainer
import com.bambook.app.playback.PlayError
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.Strings
import kotlinx.coroutines.launch

internal fun PlayError.message(s: Strings) = when (this) {
    PlayError.ACCESS -> s.t("تعذّر فتح الملف الصوتي: فُقد إذن الوصول أو نُقل الملف", "Can't open the audio file: access was lost or it was moved")
    PlayError.FORMAT -> s.t("هاتفك لا يدعم تشغيل صيغة هذا الملف", "This phone can't play this file's format")
}

/** Says why nothing plays; for lost access it also offers to pick the folder again, which keeps positions and covers. */
@Composable
internal fun PlayErrorCard(container: AppContainer, s: Strings, error: PlayError, modifier: Modifier = Modifier, onRestored: () -> Unit = {}) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) container.appScope.launch { container.audio.addRoot(uri); onRestored() }
    }
    Column(modifier.fillMaxWidth().soft(Tone.CORAL, RoundedCornerShape(24.dp)).padding(16.dp)) {
        Text(error.message(s), color = Tone.CORAL.colors.fg, style = MaterialTheme.typography.titleSmall)
        if (error == PlayError.ACCESS) {
            Text(
                s.t("اختر مجلد الصوتيات مرة أخرى. سيبقى موضع توقفك في الكتب والأغلفة كما هما.", "Pick the audiobooks folder again. Your positions and covers stay."),
                color = Tone.CORAL.colors.fg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            PillButton(s.t("اختيار المجلد", "Pick folder"), Icons.Rounded.CreateNewFolder, dark = true) { pick.launch(null) }
        }
    }
}
