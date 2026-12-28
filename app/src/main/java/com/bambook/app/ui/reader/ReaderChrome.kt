package com.bambook.app.ui.reader

import androidx.compose.foundation.layout.widthIn
import com.bambook.app.ui.components.clearSides
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bambook.app.BambookApp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.bambook.app.ui.components.LitDial
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.ThinSlider
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.tr
import com.bambook.app.ui.theme.Bam

/**
 * Floating controls shared by all readers: round buttons and the title on top, a dark panel below with the
 * progress dial, [detail] (progress line or page slider) and a row of [tools].
 */
@Composable
fun BoxScope.ReaderChrome(
    visible: Boolean,
    title: String,
    heading: String,
    subtitle: String,
    progress: Float,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    detail: @Composable () -> Unit = {},
    tools: @Composable RowScope.() -> Unit = {},
    more: (@Composable RowScope.() -> Unit)? = null,
) {
    val offer = LocalAddOffer.current
    if (offer != null) AnimatedVisibility(!visible && offer.open && offer.fresh, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
        AddButton(offer, Modifier.navigationBarsPadding().padding(bottom = 18.dp))
    }
    AnimatedVisibility(visible, enter = fadeIn() + slideInVertically { -it / 2 }, exit = fadeOut() + slideOutVertically { -it / 2 }, modifier = Modifier.align(Alignment.TopCenter)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().clearSides().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, tr("رجوع", "Back"), tone = Tone.FLOAT, size = 44.dp, onClick = onBack)
            Box(
                Modifier.weight(1f).height(44.dp).soft(Tone.FLOAT, RoundedCornerShape(50)).padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text(title, color = Tone.FLOAT.colors.fg, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            actions()
        }
    }
    AnimatedVisibility(visible, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }, modifier = Modifier.align(Alignment.BottomCenter)) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().navigationBarsPadding().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (offer?.open == true) AddButton(offer, Modifier.padding(bottom = 12.dp))
            Column(
                Modifier.fillMaxWidth().soft(Tone.DEEP, RoundedCornerShape(34.dp), 14.dp)
                    // Taps between the buttons must not turn the page underneath.
                    .pointerInput(Unit) { detectTapGestures { } }.padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LitDial(progress, Modifier.size(84.dp), night = true) {
                        Text("${(progress * 100).toInt()}%", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Normal)
                    }
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(heading, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(subtitle, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            PaperButton()
                        }
                        detail()
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
                ) { tools() }
                if (more != null) Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
                ) { more() }
            }
        }
    }
}

/** Turns the whole app grey and back, in every kind of book. */
@Composable
private fun PaperButton() {
    val settings = (LocalContext.current.applicationContext as BambookApp).container.settings
    val paper by settings.paper.collectAsStateWithLifecycle()
    RoundButton(
        if (paper) Icons.Rounded.Palette else Icons.Rounded.Contrast, if (paper) tr("إعادة الألوان", "Back to colours") else tr("وضع الورق", "Paper mode"),
        Modifier.padding(start = 8.dp), tone = Tone.NIGHT,
    ) { settings.setPaper(!paper) }
}

@Composable
fun ChromeIcon(icon: ImageVector, label: String, tint: Color = Tone.FLOAT.colors.fg, onClick: () -> Unit) {
    RoundButton(icon, label, tone = Tone.FLOAT, size = 44.dp, tint = tint, onClick = onClick)
}

@Composable
fun ReaderSlider(value: Float, onChange: (Float) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    ThinSlider(value, onChange, onDone, modifier, track = Color.White.copy(alpha = 0.18f), bar = Bam.CoralOnDark)
}
