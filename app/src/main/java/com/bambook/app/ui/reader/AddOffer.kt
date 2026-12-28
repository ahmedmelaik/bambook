package com.bambook.app.ui.reader

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.i18n.tr
import kotlinx.coroutines.delay

/** The offer to add a file that was opened from another app. Null for the books of the library. */
val LocalAddOffer = staticCompositionLocalOf<AddOffer?> { null }

class AddOffer(private val onAdd: () -> Unit) {
    /** There is still something to say: the offer, or for a moment that it was taken. */
    var open by mutableStateOf(true)
        private set

    /** The file was just opened: the button lies over the page by itself. Later it comes with the reader's menu. */
    var fresh by mutableStateOf(true)
        private set
    var added by mutableStateOf(false)
        private set

    fun add() { if (!added) { added = true; onAdd() } }

    suspend fun settle() {
        if (added) { delay(2_500); open = false } else { delay(12_000); fresh = false }
    }
}

@Composable
internal fun AddButton(offer: AddOffer, modifier: Modifier = Modifier) {
    if (offer.added) PillButton(tr("أُضيف إلى مكتبتي", "Added to my library"), Icons.Rounded.Check, modifier) { }
    else PillButton(tr("إضافة إلى مكتبتي", "Add to my library"), Icons.Rounded.LibraryAdd, modifier) { offer.add() }
}
