package com.gokhan.goflows.data.backup

import com.gokhan.goflows.data.backup.BackupValidation.Problem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupValidationTest {

    /** Yedekteki iç içe bölümler JSON metni olarak saklanır; testte de öyle kurulur. */
    private fun quoted(json: String) = "\"" + json.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private val validTransactions = """[{"id":"t1","title":"Market","amount":125.5,"type":"EXPENSE","category":"FOOD","timestampMillis":1765000000000}]"""

    private fun backup(
        transactions: String = quoted(validTransactions),
        extra: String = ""
    ) = """{"transactions_json":$transactions,"category_limits_json":${quoted("{}")},""" +
        """"savings_contributions_json":${quoted("[]")},"savings_target":1000.0,"savings_current":250.0,""" +
        """"main_currency":"TRY","accounts_json":${quoted("[]")},""" +
        """"investments_json":${quoted("""{"assets":[],"trades":[]}""")},"custom_categories_json":${quoted("[]")}$extra}"""

    @Test
    fun `a backup written by the app is accepted`() {
        assertNull(BackupValidation.problemOf(backup()))
    }

    @Test
    fun `an empty but well formed backup is accepted`() {
        assertNull(BackupValidation.problemOf(backup(transactions = quoted("[]"))))
        assertNull(BackupValidation.problemOf("""{"main_currency":"TRY","transactions_json":""}"""))
    }

    @Test
    fun `text that is not a json object is rejected`() {
        assertEquals(Problem.NOT_JSON_OBJECT, BackupValidation.problemOf("hello"))
        assertEquals(Problem.NOT_JSON_OBJECT, BackupValidation.problemOf("[1,2,3]"))
        assertEquals(Problem.NOT_JSON_OBJECT, BackupValidation.problemOf("{\"transactions_json\":"))
    }

    @Test
    fun `json from another app is rejected`() {
        assertEquals(Problem.NOT_FLOWS_BACKUP, BackupValidation.problemOf("""{"name":"x","items":[]}"""))
        assertEquals(Problem.NOT_FLOWS_BACKUP, BackupValidation.problemOf("{}"))
    }

    @Test
    fun `broken transactions section is rejected instead of wiping data`() {
        assertEquals(Problem.MALFORMED_SECTION, BackupValidation.problemOf(backup(transactions = quoted("[{\"id\":"))))
        assertEquals(Problem.MALFORMED_SECTION, BackupValidation.problemOf(backup(transactions = quoted("{}"))))
        assertEquals(Problem.MALFORMED_SECTION, BackupValidation.problemOf(backup(transactions = "[]")))
    }

    @Test
    fun `transactions that the app cannot read are rejected`() {
        val unreadable = """[{"id":"t1","amount":0,"type":"EXPENSE"},{"id":"t2","amount":10,"type":"UNKNOWN"}]"""
        assertEquals(Problem.NO_VALID_TRANSACTIONS, BackupValidation.problemOf(backup(transactions = quoted(unreadable))))
    }

    @Test
    fun `broken savings value is rejected`() {
        val json = """{"transactions_json":${quoted(validTransactions)},"savings_target":"abc"}"""
        assertEquals(Problem.MALFORMED_SECTION, BackupValidation.problemOf(json))
    }

    @Test
    fun `broken investments section is rejected`() {
        val json = """{"transactions_json":${quoted(validTransactions)},"investments_json":${quoted("[1]")}}"""
        assertEquals(Problem.MALFORMED_SECTION, BackupValidation.problemOf(json))
    }
}
