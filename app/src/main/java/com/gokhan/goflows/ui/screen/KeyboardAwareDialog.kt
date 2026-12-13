package com.gokhan.goflows.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * AlertDialog ile aynı düzende, klavyeye duyarlı pencere.
 *
 * Pencere kenardan kenara çizilir ve [imePadding] ile klavye yüksekliği kadar yukarı itilir;
 * klavye animasyonu kare kare uygulandığı için pencere klavyeyle birlikte yumuşakça kayar.
 * Yer yetmezse yalnızca içerik bölümü küçülür (içerik kendi kaydırmasını taşır), başlık ve
 * düğmeler her zaman klavyenin üstünde görünür.
 */
@Composable
internal fun KeyboardAwareDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    containerColor: Color = GoFlowsColors.card,
    tonalElevation: Dp = 0.dp,
    text: (@Composable () -> Unit)? = null
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val outsideInteraction = remember { MutableInteractionSource() }
        val insideInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Pencere dışına dokunmak AlertDialog'daki gibi kapatır.
                .clickable(interactionSource = outsideInteraction, indication = null, onClick = onDismissRequest)
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    // Pencerenin içine dokunmak kapatmamalı.
                    .clickable(interactionSource = insideInteraction, indication = null) {},
                shape = RoundedCornerShape(28.dp),
                color = containerColor,
                tonalElevation = tonalElevation
            ) {
                Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 18.dp)) {
                    if (title != null) {
                        title()
                        Spacer(Modifier.height(16.dp))
                    }
                    if (text != null) {
                        // fill = false: içerik kısaysa pencere de kısa kalır; uzunsa kalan yere sığar.
                        Box(Modifier.weight(1f, fill = false)) { text() }
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        dismissButton?.invoke()
                        confirmButton()
                    }
                }
            }
        }
    }
}
