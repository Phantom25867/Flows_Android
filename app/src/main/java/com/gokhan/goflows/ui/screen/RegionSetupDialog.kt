package com.gokhan.goflows.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gokhan.goflows.R
import com.gokhan.goflows.data.currency.AppCountry
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.currency.pinnedFirst
import com.gokhan.goflows.i18n.AppLanguage
import com.gokhan.goflows.i18n.Strings
import com.gokhan.goflows.i18n.txt

/** İlk açılışta seçilen ülke (storageName) ve para birimi (kod); Ayarlar'daki listelerde en üstte gösterilir. */
internal const val REGION_SETUP_COUNTRY_KEY = "region_setup_country"
internal const val REGION_SETUP_CURRENCY_KEY = "region_setup_currency"
/** İlk açılış sorusu gösterildi ama henüz cevaplanmadı. */
internal const val REGION_SETUP_PENDING_KEY = "region_setup_pending"

/** Kurulum ekranında aynı anda açık olabilen tek liste. */
private enum class SetupSection { COUNTRY, LANGUAGE, CURRENCY }

/**
 * İlk açılış kurulumu: tek ekran. Üstte ülke, altında uygulama dili, en altta para birimi. Ülke
 * (indirilen ülke tahmini) seçili gelir; para birimi ülkenin para birimine göre önerilir. Her satıra
 * dokununca liste açılır. "Devam et" ile tek seferde kaydedilir. Dil değişimi etkinliği yeniden
 * oluşturduğu için uygulaması da bu düğmeye basılınca yapılır.
 */
@Composable
internal fun RegionSetupDialog(
    guessedCountry: AppCountry,
    initialLanguage: AppLanguage,
    onDone: (AppCountry, AppCurrency, AppLanguage) -> Unit
) {
    val context = LocalContext.current
    val locale = Strings.locale
    var country by rememberSaveable { mutableStateOf(guessedCountry) }
    var currency by rememberSaveable { mutableStateOf(guessedCountry.defaultCurrency) }
    var language by rememberSaveable { mutableStateOf(initialLanguage) }
    var expanded by rememberSaveable { mutableStateOf<SetupSection?>(null) }

    fun toggle(section: SetupSection) {
        expanded = if (expanded == section) null else section
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = GoFlowsColors.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    txt(R.string.region_setup_title),
                    color = GoFlowsColors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp
                )
                Text(
                    txt(R.string.region_setup_hint),
                    color = GoFlowsColors.textSecondary,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(8.dp))

                SetupField(
                    label = txt(R.string.ulke),
                    value = country.displayName(locale),
                    expanded = expanded == SetupSection.COUNTRY,
                    onToggle = { toggle(SetupSection.COUNTRY) }
                ) {
                    AppCountry.sortedFor(locale).pinnedFirst(guessedCountry).forEach { option ->
                        RegionSetupRow(option.displayName(locale), option == country) {
                            country = option
                            // Ülke değişince önerilen para birimi de o ülkeninki olur.
                            currency = option.defaultCurrency
                            expanded = null
                        }
                    }
                }

                SetupField(
                    label = txt(R.string.uygulama_dili),
                    value = if (language == AppLanguage.SYSTEM) {
                        txt(R.string.cihaz_dili, AppLanguage.effective(context).nativeName)
                    } else {
                        language.nativeName
                    },
                    expanded = expanded == SetupSection.LANGUAGE,
                    onToggle = { toggle(SetupSection.LANGUAGE) }
                ) {
                    AppLanguage.entries.forEach { option ->
                        val label = if (option == AppLanguage.SYSTEM) {
                            txt(R.string.cihaz_dili, AppLanguage.effective(context).nativeName)
                        } else {
                            option.nativeName
                        }
                        RegionSetupRow(label, option == language) {
                            language = option
                            expanded = null
                        }
                    }
                }

                SetupField(
                    label = txt(R.string.acc_currency),
                    value = "${currency.symbol}  ${currency.displayName(locale)} (${currency.code})",
                    expanded = expanded == SetupSection.CURRENCY,
                    onToggle = { toggle(SetupSection.CURRENCY) }
                ) {
                    AppCurrency.pickerOrder(country.defaultCurrency).forEach { option ->
                        RegionSetupRow(
                            "${option.symbol}  ${option.displayName(locale)} (${option.code})",
                            option == currency
                        ) {
                            currency = option
                            expanded = null
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { onDone(country, currency, language) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoFlowsColors.accent,
                        contentColor = GoFlowsColors.onAccent
                    )
                ) {
                    Text(txt(R.string.devam_et), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Etiketi ve seçili değeri gösteren satır; dokununca altında seçenek listesi açılır. */
@Composable
private fun SetupField(
    label: String,
    value: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    options: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(GoFlowsColors.card)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, color = GoFlowsColors.textSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(2.dp))
                Text(
                    value,
                    color = GoFlowsColors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
            }
            Icon(
                if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = GoFlowsColors.textSecondary
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                content = options
            )
        }
    }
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
