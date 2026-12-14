package com.gokhan.goflows.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveApiTest {

    @Test
    fun `backup list is parsed and sorted newest first`() {
        val body = """
            {"files":[
              {"id":"a","name":"GoFlows-2026-12-01_10-00.json","modifiedTime":"2026-12-01T10:00:00.000Z","size":"1200"},
              {"id":"b","name":"GoFlows-2026-12-14_09-30.json","modifiedTime":"2026-12-14T09:30:00.000Z","size":"1500"},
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
            """{"name":"GoFlows","mimeType":"application/vnd.google-apps.folder"}""",
            DriveApi.fileMetadata("GoFlows", null, "application/vnd.google-apps.folder")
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
}
