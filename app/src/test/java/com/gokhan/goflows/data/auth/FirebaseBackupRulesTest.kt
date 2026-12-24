package com.gokhan.goflows.data.auth

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.Base64

/**
 * Firebase Auth oturum dosyasının adı uygulama kimliğinden (mobilesdk_app_id) türetilir. Firebase'de yeni
 * Android uygulaması açılınca ad değişir; yedekleme kuralları eskisini dışlamaya devam ederse oturum
 * başka cihaza taşınır. Bu test, kuralları google-services.json ile aynı tutar.
 */
class FirebaseBackupRulesTest {

    private fun file(path: String): File =
        listOf(File(path), File("app/$path")).first { it.isFile }

    private val sessionFile: String by lazy {
        val appId = Json.parseToJsonElement(file("google-services.json").readText()).jsonObject
            .getValue("client").jsonArray
            .map { it.jsonObject.getValue("client_info").jsonObject }
            .first {
                it.getValue("android_client_info").jsonObject.getValue("package_name").jsonPrimitive.content == "app.flowsbudget"
            }
            .getValue("mobilesdk_app_id").jsonPrimitive.content
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val app = encoder.encodeToString("[DEFAULT]".toByteArray())
        val id = encoder.encodeToString(appId.toByteArray())
        "com.google.firebase.auth.api.Store.$app+$id.xml"
    }

    private fun excludeCount(path: String): Int =
        file(path).readText().split("path=\"$sessionFile\"").size - 1

    @Test
    fun `yedekleme kurallari guncel firebase oturum dosyasini dislar`() {
        assertEquals(1, excludeCount("src/main/res/xml/backup_rules.xml"))
        // Bulut yedeği ve cihazdan cihaza aktarım.
        assertEquals(2, excludeCount("src/main/res/xml/data_extraction_rules.xml"))
    }
}
