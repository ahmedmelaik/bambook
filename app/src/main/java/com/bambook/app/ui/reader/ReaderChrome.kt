package com.bambook.app.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.bambook.app.ui.theme.Bam

/** Floating top & bottom bars shared by all readers. */
@Composable
fun BoxScope.ReaderChrome(
    visible: Boolean,
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    bottom: @Composable () -> Unit = {},
) {
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp)
                .shadow(10.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp))
                .background(Bam.Paper).padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
            Box(Modifier.weight(1f)) { ReaderTitle(title, subtitle) }
            actions()
        }
    }
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)
                .shadow(10.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp))
                .background(Bam.Forest).padding(horizontal = 12.dp, vertical = 6.dp),
        ) { bottom() }
    }
}

@Composable
fun ChromeIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: androidx.compose.ui.graphics.Color = Bam.Ink, onClick: () -> Unit) {
    IconButton(onClick) { Icon(icon, label, tint = tint) }
}

@Composable
fun ReaderSlider(value: Float, steps: Int, onChange: (Float) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    Slider(
        value = value, onValueChange = onChange, onValueChangeFinished = onDone,
        valueRange = 0f..1f,
        modifier = modifier,
        colors = SliderDefaults.colors(thumbColor = Bam.Coral, activeTrackColor = Bam.Coral, inactiveTrackColor = Bam.OnDark.copy(alpha = 0.3f)),
    )
}
