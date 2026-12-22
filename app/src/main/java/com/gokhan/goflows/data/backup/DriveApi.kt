package com.gokhan.goflows.data.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant

/**
 * Google Drive REST v3 ile yedekleme. Yalnızca "drive.file" yetkisi kullanılır: uygulama
 * Drive'da sadece kendi oluşturduğu dosyaları görür, kullanıcının diğer dosyalarına erişemez.
 *
 * Yedekler kullanıcının Drive'ında görünür bir "Flows" klasörüne JSON olarak yazılır;
 * böylece kullanıcı onları Drive'da görebilir, indirebilir ya da silebilir.
 *
 * Bu dosya Android'e bağımlı değildir (HttpURLConnection + kotlinx.serialization); ayrıştırma
 * ve istek gövdesi kurulumu JVM birim testleriyle doğrulanır.
 */
data class DriveBackupFile(
    val id: String,
    val name: String,
    val modifiedAtMillis: Long,
    val sizeBytes: Long
)

class DriveApiException(val code: Int, message: String) : IOException(message)

object DriveApi {
    const val SCOPE = "https://www.googleapis.com/auth/drive.file"
    const val FOLDER_NAME = "Flows"
    /** Uygulamanın eski adıyla açılmış klasör; bulunursa yeniden adlandırılır, içindeki yedekler korunur. */
    const val LEGACY_FOLDER_NAME = "GoFlows"
    /** Yedek listesinde en fazla bu kadar sayfa okunur (100 × 20 = 2000 dosya). */
    private const val MAX_LIST_PAGES = 20
    /** Otomatik yedeklerin dosya adı öneki; yalnızca bunlar budanır, elle alınan yedekler silinmez. */
    const val AUTO_PREFIX = "Flows-auto-"
    private const val LEGACY_AUTO_PREFIX = "GoFlows-auto-"
    private const val FOLDER_MIME = "application/vnd.google-apps.folder"
    private const val API = "https://www.googleapis.com/drive/v3"
    private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
    private const val TIMEOUT_MS = 30_000

    private val json = Json { ignoreUnknownKeys = true }

    // -------------------------------------------------------------------------
    // Saf yardımcılar (birim testli)
    // -------------------------------------------------------------------------

    /** Drive sorgu dizgisindeki tek tırnak ve ters bölüyü kaçırır. */
    fun escapeQuery(value: String): String = value.replace("\\", "\\\\").replace("'", "\\'")

    fun folderQuery(name: String = FOLDER_NAME): String =
        "name = '${escapeQuery(name)}' and mimeType = '$FOLDER_MIME' and trashed = false and 'root' in parents"

    fun backupsQuery(folderId: String): String =
        "'${escapeQuery(folderId)}' in parents and trashed = false and mimeType = 'application/json'"

    /** "files" listesindeki ilk dosyanın kimliği; yoksa null. */
    fun parseFirstId(body: String): String? =
        filesOf(body).firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull

    /** Sonraki sayfanın belirteci; son sayfada ya da bozuk yanıtta null. */
    fun parseNextPageToken(body: String): String? =
        runCatching { json.parseToJsonElement(body).jsonObject.string("nextPageToken") }.getOrNull()

    fun parseBackupList(body: String): List<DriveBackupFile> =
        filesOf(body).mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            val id = o.string("id") ?: return@mapNotNull null
            DriveBackupFile(
                id = id,
                name = o.string("name").orEmpty(),
                modifiedAtMillis = o.string("modifiedTime")
                    ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L,
                sizeBytes = o["size"]?.jsonPrimitive?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() } ?: 0L
            )
        }.sortedByDescending { it.modifiedAtMillis }

    /**
     * Saklanacak sayının dışında kalan otomatik yedekler (en yeniler tutulur). Elle alınan
     * yedekler ve klasöre kullanıcının koyduğu başka dosyalar hiçbir zaman listeye girmez.
     */
    fun autoBackupsToPrune(files: List<DriveBackupFile>, keep: Int): List<DriveBackupFile> =
        files.filter { isAutoBackup(it.name) }
            .sortedByDescending { it.modifiedAtMillis }
            .drop(keep.coerceAtLeast(0))

    /** Otomatik yedek mi (eski "GoFlows-auto-" adlı yedekler dahil). */
    fun isAutoBackup(name: String): Boolean = name.startsWith(AUTO_PREFIX) || name.startsWith(LEGACY_AUTO_PREFIX)

    fun parseId(body: String): String? =
        runCatching { json.parseToJsonElement(body).jsonObject.string("id") }.getOrNull()

    fun parseUserEmail(body: String): String? = runCatching {
        json.parseToJsonElement(body).jsonObject["user"]?.jsonObject?.string("emailAddress")
    }.getOrNull()

    /** Drive hata gövdesindeki iletiyi okur ("error.message"). */
    fun parseErrorMessage(body: String): String? = runCatching {
        json.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.string("message")
    }.getOrNull()

    /** multipart/related yükleme gövdesi: önce JSON üst veri, sonra dosya içeriği. */
    fun multipartBody(boundary: String, metadataJson: String, content: String, contentMime: String): ByteArray {
        val text = buildString {
            append("--").append(boundary).append("\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadataJson).append("\r\n")
            append("--").append(boundary).append("\r\n")
            append("Content-Type: ").append(contentMime).append("\r\n\r\n")
            append(content).append("\r\n")
            append("--").append(boundary).append("--\r\n")
        }
        return text.toByteArray(Charsets.UTF_8)
    }

    fun fileMetadata(name: String, parentId: String?, mime: String): String = buildString {
        append("{\"name\":").append(jsonString(name))
        append(",\"mimeType\":").append(jsonString(mime))
        if (parentId != null) append(",\"parents\":[").append(jsonString(parentId)).append("]")
        append("}")
    }

    private fun jsonString(value: String): String = kotlinx.serialization.json.JsonPrimitive(value).toString()

    private fun filesOf(body: String): JsonArray =
        runCatching { json.parseToJsonElement(body).jsonObject["files"]?.jsonArray }.getOrNull() ?: JsonArray(emptyList())

    private fun JsonObject.string(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull

    // -------------------------------------------------------------------------
    // Ağ çağrıları (arka plan iş parçacığında çağrılmalı)
    // -------------------------------------------------------------------------

    fun userEmail(token: String): String? =
        parseUserEmail(request(token, "GET", "$API/about?fields=${enc("user(emailAddress)")}"))

    /**
     * "Flows" klasörünü bulur, yoksa oluşturur. Eski adla ("GoFlows") açılmış klasör varsa yeni
     * klasör açılmaz, o klasör yeniden adlandırılır; böylece önceki yedekler listede kalır.
     */
    fun ensureFolder(token: String): String {
        findFolder(token, FOLDER_NAME)?.let { return it }
        findFolder(token, LEGACY_FOLDER_NAME)?.let { legacy ->
            // Ad değiştirilemezse de (ör. geçici ağ hatası) eski klasör kullanılmaya devam eder.
            runCatching {
                request(
                    token, "PATCH", "$API/files/${enc(legacy)}?fields=id",
                    body = ("{\"name\":" + jsonString(FOLDER_NAME) + "}").toByteArray(Charsets.UTF_8),
                    contentType = "application/json; charset=UTF-8"
                )
            }
            return legacy
        }
        val created = request(
            token, "POST", "$API/files?fields=id",
            body = fileMetadata(FOLDER_NAME, null, FOLDER_MIME).toByteArray(Charsets.UTF_8),
            contentType = "application/json; charset=UTF-8"
        )
        return parseId(created) ?: throw DriveApiException(-1, "folder id missing")
    }

    private fun findFolder(token: String, name: String): String? = parseFirstId(
        request(token, "GET", "$API/files?spaces=drive&fields=${enc("files(id)")}&q=${enc(folderQuery(name))}")
    )

    fun upload(token: String, folderId: String, fileName: String, content: String): DriveBackupFile {
        val boundary = "flows-" + System.nanoTime()
        val body = multipartBody(
            boundary,
            fileMetadata(fileName, folderId, "application/json"),
            content,
            "application/json; charset=UTF-8"
        )
        val response = request(
            token, "POST", "$UPLOAD?uploadType=multipart&fields=${enc("id,name,modifiedTime,size")}",
            body = body,
            contentType = "multipart/related; boundary=$boundary"
        )
        return parseBackupList("{\"files\":[$response]}").firstOrNull()
            ?: throw DriveApiException(-1, "upload response missing id")
    }

    /**
     * Klasördeki bütün yedekler (sayfa sayfa). Tek sayfa (50) yetmez: elle alınan yedekler hiç
     * silinmediği için klasör büyür ve budama eski otomatik yedekleri hiç görmezdi.
     */
    fun listBackups(token: String, folderId: String): List<DriveBackupFile> {
        val all = mutableListOf<DriveBackupFile>()
        var pageToken: String? = null
        var pages = 0
        do {
            val body = request(
                token, "GET",
                "$API/files?spaces=drive&pageSize=100&orderBy=${enc("modifiedTime desc")}" +
                    "&fields=${enc("nextPageToken,files(id,name,modifiedTime,size)")}&q=${enc(backupsQuery(folderId))}" +
                    (pageToken?.let { "&pageToken=${enc(it)}" } ?: "")
            )
            all += parseBackupList(body)
            pageToken = parseNextPageToken(body)
            pages++
        } while (pageToken != null && pages < MAX_LIST_PAGES)
        return all
    }

    fun download(token: String, fileId: String): String =
        request(token, "GET", "$API/files/${enc(fileId)}?alt=media")

    /** Dosyayı kalıcı olarak siler (drive.file: yalnızca uygulamanın oluşturduğu dosyalar). */
    fun delete(token: String, fileId: String) {
        request(token, "DELETE", "$API/files/${enc(fileId)}")
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun request(
        token: String,
        method: String,
        url: String,
        body: ByteArray? = null,
        contentType: String? = null
    ): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            // HttpURLConnection PATCH desteklemez; Google API'leri bu başlıkla POST'u PATCH sayar.
            if (method == "PATCH") {
                requestMethod = "POST"
                setRequestProperty("X-HTTP-Method-Override", "PATCH")
            } else {
                requestMethod = method
            }
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", contentType ?: "application/octet-stream")
                setFixedLengthStreamingMode(body.size)
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { input ->
                val out = ByteArrayOutputStream()
                input.copyTo(out)
                out.toString("UTF-8")
            }.orEmpty()
            if (code !in 200..299) throw DriveApiException(code, parseErrorMessage(text) ?: "HTTP $code")
            return text
        } finally {
            connection.disconnect()
        }
    }
}
