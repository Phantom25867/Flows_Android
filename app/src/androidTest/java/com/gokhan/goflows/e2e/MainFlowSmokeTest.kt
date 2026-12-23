package com.gokhan.goflows.e2e

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gokhan.goflows.R
import com.gokhan.goflows.data.currency.AppCountry
import com.gokhan.goflows.data.currency.AppCurrency
import com.gokhan.goflows.data.local.UserDataStore
import com.gokhan.goflows.i18n.Strings
import com.gokhan.goflows.i18n.txt
import com.gokhan.goflows.ui.screen.GoFlowsMainScreen
import com.gokhan.goflows.ui.theme.GoFlowsTheme
import com.gokhan.goflows.ui.theme.ThemeState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Ana ekranın uçtan uca duman testi (emülatörde): ilk açılış bölge sorusu, gider ekleme ve tutar biçimi,
 * sekmeler arası gezinti ve Ayarlar. Firebase girişi gerektirmez; ana ekran sahte bir kullanıcıyla açılır.
 */
@RunWith(AndroidJUnit4::class)
class MainFlowSmokeTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun open(userId: String) {
        // Bildirim izni penceresi ekranı örtüp testi durdurmasın diye izni önceden ver.
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                context.packageName,
                android.Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        Strings.bind(rule.activity)
        ThemeState.load(rule.activity)
        rule.setContent { GoFlowsTheme { GoFlowsMainScreen(userId = userId) } }
        rule.waitForIdle()
    }

    private fun clickText(text: String) {
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        val node = rule.onAllNodesWithText(text).onFirst()
        // Düğme ekranın dışında kalabilir (küçük ekran, kaydırmalı form); dokunma yerine tıklama eylemini çağır.
        if (node.fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick) != null) {
            node.performSemanticsAction(SemanticsActions.OnClick)
        } else {
            node.performClick()
        }
        rule.waitForIdle()
    }

    private fun assertShown(text: String, substring: Boolean = false) {
        try {
            rule.waitUntil(10_000) {
                rule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: Throwable) {
            // Hata ayıklamak için ekrandaki tüm pencerelerin ağacını hata mesajına ekle.
            val tree = runCatching {
                rule.onAllNodes(isRoot(), useUnmergedTree = true).printToString(maxDepth = Int.MAX_VALUE)
            }.getOrElse { it.toString() }
            throw AssertionError("'$text' bulunamadı. Ekran:\n$tree", e)
        }
    }

    private fun hasClickLabel(label: String) = SemanticsMatcher("click label = $label") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == label
    }

    @Test
    fun firstLaunchAsksRegionThenOpensDashboard() {
        open("e2e-region-${System.nanoTime()}")
        // İlk açılış kurulumu tek ekran (ülke, dil, para birimi); bulut yanıtı yoksa 5 sn sonra açılır.
        assertShown(txt(R.string.region_setup_title))
        clickText(txt(R.string.devam_et))
        assertShown(txt(R.string.genel_bakis))
    }

    @Test
    fun addExpenseShowsTurkishAmountAndAllTabsOpen() {
        val uid = "e2e-tr-${System.nanoTime()}"
        UserDataStore.userPrefs(context, uid).edit(commit = true) {
            putString("currency", AppCurrency.TRY.displayLabel)
            putString("profile_country", AppCountry.TURKEY.storageName)
        }
        open(uid)

        // Gider ekle: orta düğme → Gider ekle → 60000 → Kaydet
        rule.waitUntil(10_000) { rule.onAllNodes(hasClickLabel(txt(R.string.hizli_islem_ekle))).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasClickLabel(txt(R.string.hizli_islem_ekle))).performClick()
        rule.mainClock.advanceTimeBy(1_000)
        clickText(txt(R.string.gider_ekle))
        rule.waitUntil(10_000) {
            rule.onAllNodes(hasSetTextAction() and hasText(txt(R.string.tutar), substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNode(hasSetTextAction() and hasText(txt(R.string.tutar), substring = true)).performTextInput("60000")
        clickText(txt(R.string.kaydet))

        // İşlemler sekmesinde tutar Türkçe biçimde görünür.
        clickText(txt(R.string.islemler))
        assertShown("60.000", substring = true)

        clickText(txt(R.string.butce))
        clickText(txt(R.string.raporlar))
        clickText(txt(R.string.genel_bakis))

        rule.onNodeWithContentDescription(txt(R.string.ayarlar)).performClick()
        rule.waitForIdle()
    }
}
