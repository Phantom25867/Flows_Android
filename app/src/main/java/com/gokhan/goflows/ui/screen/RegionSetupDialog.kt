package com.gokhan.goflows.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.gokhan.goflows.R
import com.gokhan.goflows.data.currency.AppCountry
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.currency.pinnedFirst
import com.gokhan.goflows.i18n.Strings
import com.gokhan.goflows.i18n.txt

/** İlk açılışta seçilen ülke (storageName) ve para birimi (kod); Ayarlar'daki listelerde en üstte gösterilir. */
internal const val REGION_SETUP_COUNTRY_KEY = "region_setup_country"
internal const val REGION_SETUP_CURRENCY_KEY = "region_setup_currency"
/** İlk açılış sorusu gösterildi ama henüz cevaplanmadı. */
internal const val REGION_SETUP_PENDING_KEY = "region_setup_pending"

/**
 * İlk açılışta bölgesel ayarlar: önce ülke (tahmin edilen ülke seçili ve en başta), sonra para
 * birimi (seçilen ülkenin para birimi seçili ve en başta, kalanı kullanım sırasıyla).
 * Dışarı dokunarak kapanmaz; iki dokunuşla bitirilir.
 */
@Composable
internal fun RegionSetupDialog(
    guessedCountry: AppCountry,
    onDone: (AppCountry, AppCurrency) -> Unit
) {
    var step by rememberSaveable { mutableStateOf(0) }
    var country by rememberSaveable { mutableStateOf(guessedCountry) }
    var currency by rememberSaveable { mutableStateOf(guessedCountry.defaultCurrency) }
    val locale = Strings.locale

    AlertDialog(
        onDismissRequest = { if (step == 1) step = 0 },
        properties = DialogProperties(dismissOnClickOutside = false, dismissOnBackPress = step == 1),
        containerColor = GoFlowsColors.card,
        title = {
            Text(
                txt(if (step == 0) R.string.ulke_secin else R.string.para_birimi_secin),
                color = GoFlowsColors.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    txt(if (step == 0) R.string.region_setup_country_hint else R.string.region_setup_currency_hint),
                    color = GoFlowsColors.textSecondary,
                    fontSize = 13.sp
                )
                Column(
                    modifier = Modifier
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (step == 0) {
                        AppCountry.sortedFor(locale).pinnedFirst(guessedCountry).forEach { option ->
                            RegionSetupRow(option.displayName(locale), option == country) {
                                country = option
                            }
                        }
                    } else {
                        AppCurrency.pickerOrder(country.defaultCurrency).forEach { option ->
                            RegionSetupRow(
                                "${option.symbol}  ${option.displayName(locale)} (${option.code})",
                                option == currency
                            ) { currency = option }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (step == 0) {
                    // Ülke değişince önerilen para birimi de o ülkeninki olur.
                    currency = country.defaultCurrency
                    step = 1
                } else {
                    onDone(country, currency)
                }
            }) {
                Text(
                    txt(if (step == 0) R.string.devam_et else R.string.tamam),
                    color = GoFlowsColors.accent,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            if (step == 1) {
                TextButton(onClick = { step = 0 }) {
                    Text(txt(R.string.geri), color = GoFlowsColors.textSecondary)
                }
            }
        }
    )
}

@Composable
private fun RegionSetupRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            color = if (selected) GoFlowsColors.accent else GoFlowsColors.textPrimary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(Icons.Default.Check, contentDescription = null, tint = GoFlowsColors.accent, modifier = Modifier.size(18.dp))
        }
    }
}
