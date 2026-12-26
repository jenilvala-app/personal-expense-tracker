package com.jenil.expensetracker

import com.jenil.expensetracker.data.DatabaseContract
import com.jenil.expensetracker.data.ExpenseRepository
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.BACKUP_SCHEMA_VERSION
import com.jenil.expensetracker.domain.BackupCodec
import com.jenil.expensetracker.domain.BackupParseResult
import com.jenil.expensetracker.domain.BackupPayload
import com.jenil.expensetracker.domain.CsvExporter
import com.jenil.expensetracker.domain.DefaultCategories
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.HistoryFilter
import com.jenil.expensetracker.domain.ReportsLogic
import com.jenil.expensetracker.domain.TransactionType
import com.jenil.expensetracker.services.BackupSyncCoordinator
import com.jenil.expensetracker.services.BackupSyncResult
import com.jenil.expensetracker.services.DriveDeleteResult
import com.jenil.expensetracker.services.DriveDownloadResult
import com.jenil.expensetracker.services.DriveRemoteClient
import com.jenil.expensetracker.services.DriveUploadResult
import com.jenil.expensetracker.services.HttpGoogleDriveClient
import com.jenil.expensetracker.services.ReceiptPhotoStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ReceiptFeatureTest {

    private val ist = ZoneId.of("Asia/Kolkata")

    @Test
    fun legacyV1BackupDecodesWithNullReceiptFields() {
        val v1Json = """
            {
              "schema_version": 1,
              "updated_at": 1700000000000,
              "categories": [{"id":"cat_food","name":"Food","updated_at":100,"deleted":false}],
              "transactions": [
                {
                  "id":"tx-v1",
                  "type":"debit",
                  "amount_paise":15000,
                  "account":"upi",
                  "to_account":null,
                  "category_id":"cat_food",
                  "note":"dinner",
                  "date_time":1700000000000,
                  "created_at":1700000000000,
                  "updated_at":1700000000000,
                  "deleted":false
                }
              ]
            }
        """.trimIndent()

        val result = BackupCodec.decode(v1Json)
        assertTrue(result is BackupParseResult.Ok)
        val tx = (result as BackupParseResult.Ok).payload.transactions.single()
        assertEquals("tx-v1", tx.id)
        assertNull(tx.receiptPhotoName)
        assertNull(tx.locationName)
        assertNull(tx.latitude)
        assertNull(tx.longitude)
    }

    @Test
    fun v2BackupRoundTripsPhotoLocationAndCoordinatesAndRejectsDecimalMoney() {
        val payload = BackupPayload(
            schemaVersion = BACKUP_SCHEMA_VERSION,
            updatedAtMillis = 1_700_000_001_000L,
            categories = DefaultCategories.seed(1_000L),
            transactions = listOf(
                ExpenseTransaction(
                    id = "tx-bill",
                    type = TransactionType.DEBIT,
                    amountPaise = 42_550L,
                    account = AccountType.UPI,
                    toAccount = null,
                    categoryId = "cat_groceries",
                    note = "Combined bill",
                    dateTimeMillis = 1_700_000_000_000L,
                    createdAtMillis = 1_700_000_000_000L,
                    updatedAtMillis = 1_700_000_000_500L,
                    deleted = false,
                    receiptPhotoName = "bill_1234.jpg",
                    locationName = "DMart, Adajan \"Surat\"",
                    latitude = 21.1959,
                    longitude = -72.8194,
                ),
            ),
        )

        val encoded = BackupCodec.encode(payload)
        val decoded = BackupCodec.decode(encoded)
        assertTrue(decoded is BackupParseResult.Ok)
        assertEquals(payload, (decoded as BackupParseResult.Ok).payload)

        val badMoneyJson = encoded.replace("42550", "425.50")
        assertTrue(BackupCodec.decode(badMoneyJson) is BackupParseResult.Corrupted)
    }

    @Test
    fun legacyV3BackupWithRecurringBillsStillDecodesCleanly() {
        val v3Json = """
            {
              "schema_version": 3,
              "updated_at": 1700000002000,
              "categories": [{"id":"cat_food","name":"Food","updated_at":100,"deleted":false}],
              "transactions": [
                {
                  "id":"tx-1",
                  "type":"debit",
                  "amount_paise":70000,
                  "account":"upi",
                  "to_account":null,
                  "category_id":"cat_food",
                  "note":"bill",
                  "date_time":1700000000000,
                  "created_at":1700000000000,
                  "updated_at":1700000000000,
                  "deleted":false,
                  "receipt_photo_name":null,
                  "location_name":null,
                  "latitude":null,
                  "longitude":null
                }
              ],
              "recurring_bills": [{"id":"b1","name":"Electricity","amount_paise":240000}]
            }
        """.trimIndent()
        val parsed = BackupCodec.decode(v3Json)
        assertTrue(parsed is BackupParseResult.Ok)
        assertEquals("tx-1", (parsed as BackupParseResult.Ok).payload.transactions.single().id)
    }

    @Test
    fun historySearchMatchesLocationNameCaseInsensitively() {
        val ts = LocalDateTime.of(2026, 12, 26, 11, 0).atZone(ist).toInstant().toEpochMilli()
        val entries = listOf(
            ExpenseTransaction(
                id = "1",
                type = TransactionType.DEBIT,
                amountPaise = 35_000L,
                account = AccountType.UPI,
                toAccount = null,
                categoryId = "cat_groceries",
                note = "monthly ration",
                dateTimeMillis = ts,
                createdAtMillis = ts,
                updatedAtMillis = ts,
                receiptPhotoName = "bill_dmart.jpg",
                locationName = "DMart, Vesu",
                latitude = 21.1418,
                longitude = 72.7709,
            ),
            ExpenseTransaction(
                id = "2",
                type = TransactionType.DEBIT,
                amountPaise = 2_000L,
                account = AccountType.CASH,
                toAccount = null,
                categoryId = "cat_tea_snacks",
                note = "chai",
                dateTimeMillis = ts,
                createdAtMillis = ts,
                updatedAtMillis = ts,
            ),
        )

        val groups = ReportsLogic.filterAndGroupTransactions(
            transactions = entries,
            filter = HistoryFilter(query = "dmart"),
            zone = ist,
        )
        assertEquals(1, groups.size)
        assertEquals(listOf("1"), groups.single().entries.map { it.id })
    }

    @Test
    fun csvExportAppendsEscapedLocationColumn() {
        val ts = LocalDateTime.of(2026, 12, 26, 14, 15).atZone(ist).toInstant().toEpochMilli()
        val entry = ExpenseTransaction(
            id = "csv-1",
            type = TransactionType.DEBIT,
            amountPaise = 99_900L,
            account = AccountType.UPI,
            toAccount = null,
            categoryId = "cat_shopping",
            note = "combined",
            dateTimeMillis = ts,
            createdAtMillis = ts,
            updatedAtMillis = ts,
            locationName = "=Reliance, Surat",
        )
        val csv = CsvExporter.export(
            transactions = listOf(entry),
            allCategoriesIncludingDeleted = DefaultCategories.seed(1L),
            startDate = LocalDate.of(2026, 12, 1),
            endDate = LocalDate.of(2026, 12, 31),
            zone = ist,
        )
        val lines = csv.lines().filter { it.isNotEmpty() }
        assertEquals("Date,Time,Type,Amount (INR),Account,To Account,Category,Note,Location", lines[0])
        assertTrue(lines[1].endsWith(",\"'=Reliance, Surat\""))
    }

    @Test
    fun extractAppDataFilesDistinguishesJsonBackupFromBillPhotos() {
        val response = """
            {"files":[
              {"id":"img-1","name":"bill_abc.jpg","modifiedTime":"2026-12-26T10:00:00Z"},
              {"id":"json-1","name":"expense_backup.json","modifiedTime":"2026-12-26T09:59:00Z"},
              {"id":"img-2","name":"bill_def.jpg","modifiedTime":"2026-12-26T09:58:00Z"}
            ]}
        """.trimIndent()
        val files = HttpGoogleDriveClient.extractAppDataFiles(response)
        assertEquals(3, files.size)
        assertEquals("json-1", files.first { it.name == "expense_backup.json" }.id)
        assertEquals("bill_abc.jpg", files.first { it.id == "img-1" }.name)
        assertTrue(DatabaseContract.DATABASE_VERSION >= 2)
    }

    @Test
    fun backupSyncUploadsAndDownloadsReceiptPhotosBetweenPhones() = runBlocking {
        val phoneABytes = byteArrayOf(1, 2, 3, 4, 5)
        val phoneAPhotos = FakePhotoStore(mutableMapOf("bill_1.jpg" to phoneABytes))
        val phoneBPhotos = FakePhotoStore()
        val drive = FakePhotoDriveClient()

        val repoA = ExpenseRepository(InMemoryExpenseStorage(), clockMillis = { 100L })
        repoA.ensureDefaultCategories()
        repoA.addTransaction(
            type = TransactionType.DEBIT,
            amountPaise = 25_000L,
            account = AccountType.UPI,
            dateTimeMillis = 100L,
            categoryId = "cat_food",
            note = "bill",
            id = "tx-1",
            receiptPhotoName = "bill_1.jpg",
            locationName = "Surat",
            latitude = 21.1702,
            longitude = 72.8311,
        )

        val syncA = BackupSyncCoordinator(repoA, drive, photoStore = phoneAPhotos, clockMillis = { 200L })
        assertTrue(syncA.sync("tok") is BackupSyncResult.Success)
        assertArrayEquals(phoneABytes, drive.binaryFiles["bill_1.jpg"])

        val repoB = ExpenseRepository(InMemoryExpenseStorage(), clockMillis = { 300L })
        repoB.ensureDefaultCategories()
        val syncB = BackupSyncCoordinator(repoB, drive, photoStore = phoneBPhotos, clockMillis = { 300L })
        assertTrue(syncB.sync("tok") is BackupSyncResult.Success)
        assertEquals("bill_1.jpg", repoB.listTransactions().single().receiptPhotoName)
        assertArrayEquals(phoneABytes, phoneBPhotos.files["bill_1.jpg"])
    }
}

private class FakePhotoStore(
    val files: MutableMap<String, ByteArray> = mutableMapOf(),
) : ReceiptPhotoStore {
    override fun exists(fileName: String): Boolean = files.containsKey(fileName)
    override fun readBytes(fileName: String): ByteArray? = files[fileName]
    override fun writeBytes(fileName: String, bytes: ByteArray) {
        files[fileName] = bytes
    }
}

private class FakePhotoDriveClient : DriveRemoteClient {
    private var backupId: String? = null
    private var backupJson: String? = null
    val binaryFiles: MutableMap<String, ByteArray> = mutableMapOf()
    private val fileIds: MutableMap<String, String> = mutableMapOf()

    override suspend fun downloadBackup(accessToken: String): DriveDownloadResult {
        val id = backupId
        val json = backupJson
        return if (id != null && json != null) DriveDownloadResult.Found(id, json) else DriveDownloadResult.NotFound
    }

    override suspend fun uploadBackup(
        accessToken: String,
        json: String,
        existingFileId: String?,
    ): DriveUploadResult {
        val id = existingFileId ?: "backup-1"
        backupId = id
        backupJson = json
        return DriveUploadResult.Success(id)
    }

    override suspend fun deleteBackup(accessToken: String): DriveDeleteResult {
        backupId = null
        backupJson = null
        binaryFiles.clear()
        fileIds.clear()
        return DriveDeleteResult.Deleted
    }

    override suspend fun listFileNames(accessToken: String): Map<String, String> = fileIds.toMap()

    override suspend fun uploadBinaryFile(
        accessToken: String,
        fileName: String,
        bytes: ByteArray,
        mimeType: String,
    ): Boolean {
        binaryFiles[fileName] = bytes
        fileIds[fileName] = "bin-$fileName"
        return true
    }

    override suspend fun downloadBinaryFile(accessToken: String, fileId: String): ByteArray? {
        val name = fileIds.entries.firstOrNull { it.value == fileId }?.key ?: return null
        return binaryFiles[name]
    }
}
