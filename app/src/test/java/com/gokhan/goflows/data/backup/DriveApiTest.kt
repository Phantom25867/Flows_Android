package com.gokhan.goflows.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveApiTest {

    @Test
    fun `backup list is parsed and sorted newest first`() {
        val body = """
            {"files":[
              {"id":"a","name":"Flows-2026-12-01_10-00.json","modifiedTime":"2026-12-01T10:00:00.000Z","size":"1200"},
              {"id":"b","name":"Flows-2026-12-14_09-30.json","modifiedTime":"2026-12-14T09:30:00.000Z","size":"1500"},
              {"name":"no id is skipped"}
            ]}
        """.trimIndent()
        val files = DriveApi.parseBackupList(body)
        assertEquals(listOf("b", "a"), files.map { it.id })
        assertEquals(1500L, files.first().sizeBytes)
        assertEquals(java.time.Instant.parse("2026-12-14T09:30:00Z").toEpochMilli(), files.first().modifiedAtMillis)
    }

    @Test
    fun `empty or broken responses give empty results`() {
        assertTrue(DriveApi.parseBackupList("{}").isEmpty())
        assertTrue(DriveApi.parseBackupList("not json").isEmpty())
        assertNull(DriveApi.parseFirstId("""{"files":[]}"""))
        assertEquals("f1", DriveApi.parseFirstId("""{"files":[{"id":"f1"}]}"""))
    }

    @Test
    fun `user email and error message are read`() {
        assertEquals("me@example.com", DriveApi.parseUserEmail("""{"user":{"emailAddress":"me@example.com"}}"""))
        assertEquals(
            "Google Drive API has not been used",
            DriveApi.parseErrorMessage("""{"error":{"code":403,"message":"Google Drive API has not been used"}}""")
        )
        assertNull(DriveApi.parseErrorMessage("<html>"))
    }

    @Test
    fun `metadata escapes names and includes parent`() {
        assertEquals(
            """{"name":"a \"b\".json","mimeType":"application/json","parents":["p1"]}""",
            DriveApi.fileMetadata("a \"b\".json", "p1", "application/json")
        )
        assertEquals(
            """{"name":"Flows","mimeType":"application/vnd.google-apps.folder"}""",
            DriveApi.fileMetadata("Flows", null, "application/vnd.google-apps.folder")
        )
    }

    @Test
    fun `multipart body has metadata then content and closing boundary`() {
        val text = DriveApi.multipartBody("B", "{\"name\":\"x\"}", "{\"v\":1}", "application/json").toString(Charsets.UTF_8)
        val expected = "--B\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n{\"name\":\"x\"}\r\n" +
            "--B\r\nContent-Type: application/json\r\n\r\n{\"v\":1}\r\n--B--\r\n"
        assertEquals(expected, text)
    }

    @Test
    fun `query values are escaped`() {
        assertEquals("it\\'s", DriveApi.escapeQuery("it's"))
        assertTrue(DriveApi.backupsQuery("id'1").startsWith("'id\\'1' in parents"))
    }

    @Test
    fun `only automatic backups beyond the newest seven are pruned`() {
        val autos = (1..10).map { DriveBackupFile("a$it", "Flows-auto-2026-12-${10 + it}_03-00.json", it * 1000L, 10) }
        val manual = DriveBackupFile("m1", "Flows-2026-12-01_10-00.json", 1L, 10)
        val pruned = DriveApi.autoBackupsToPrune((autos + manual).shuffled(), keep = 7)
        assertEquals(listOf("a3", "a2", "a1"), pruned.map { it.id })
        assertTrue(DriveApi.autoBackupsToPrune(autos.take(7) + manual, keep = 7).isEmpty())
    }

    @Test
    fun `old GoFlows automatic backups are still pruned but manual ones never`() {
        val legacyAutos = (1..5).map { DriveBackupFile("g$it", "GoFlows-auto-2026-11-${10 + it}_03-00.json", it * 1000L, 10) }
        val newAutos = (1..5).map { DriveBackupFile("n$it", "Flows-auto-2026-12-${10 + it}_03-00.json", 10_000L + it * 1000L, 10) }
        val legacyManual = DriveBackupFile("m0", "GoFlows-2026-10-01_10-00.json", 1L, 10)
        val pruned = DriveApi.autoBackupsToPrune((legacyAutos + newAutos + legacyManual).shuffled(), keep = 7)
        assertEquals(listOf("g3", "g2", "g1"), pruned.map { it.id })
        assertTrue(DriveApi.isAutoBackup("GoFlows-auto-2026-11-11_03-00.json"))
        assertTrue(DriveApi.isAutoBackup("Flows-auto-2026-12-11_03-00.json"))
        assertFalse(DriveApi.isAutoBackup("GoFlows-2026-10-01_10-00.json"))
    }

    @Test
    fun `folder query can look up the legacy folder name`() {
        assertTrue(DriveApi.folderQuery().startsWith("name = 'Flows'"))
        assertTrue(DriveApi.folderQuery(DriveApi.LEGACY_FOLDER_NAME).startsWith("name = 'GoFlows'"))
    }
}
