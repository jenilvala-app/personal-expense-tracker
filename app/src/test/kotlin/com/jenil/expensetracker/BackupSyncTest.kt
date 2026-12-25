package com.jenil.expensetracker

import com.jenil.expensetracker.data.ExpenseRepository
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.BackupCodec
import com.jenil.expensetracker.domain.BackupParseResult
import com.jenil.expensetracker.domain.BackupPayload
import com.jenil.expensetracker.domain.DefaultCategories
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.TransactionType
import com.jenil.expensetracker.services.BackupSyncCoordinator
import com.jenil.expensetracker.services.BackupSyncResult
import com.jenil.expensetracker.services.DriveDeleteResult
import com.jenil.expensetracker.services.DriveDownloadResult
import com.jenil.expensetracker.services.DriveRemoteClient
import com.jenil.expensetracker.services.DriveUploadResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSyncTest {

    @Test
    fun jsonCodecRoundTripsUnicodeEscapesNullsAndDeletes() {
        val original = BackupPayload(
            updatedAtMillis = 1_700_000_000_999L,
            categories = DefaultCategories.seed(1_000L),
            transactions = listOf(
                ExpenseTransaction(
                    id = "tx-1",
                    type = TransactionType.DEBIT,
                    amountPaise = 123_456_789_012L,
                    account = AccountType.UPI,
                    toAccount = null,
                    categoryId = "cat_tea_snacks",
                    note = "Chai ₹20 \"special\"\nline2\\end",
                    dateTimeMillis = 1_700_000_000_000L,
                    createdAtMillis = 1_700_000_000_000L,
                    updatedAtMillis = 1_700_000_000_500L,
                    deleted = true,
                ),
            ),
        )
        val encoded = BackupCodec.encode(original)
        val decoded = BackupCodec.decode(encoded)
        assertTrue(decoded is BackupParseResult.Ok)
        assertEquals(original, (decoded as BackupParseResult.Ok).payload)
    }

    @Test
    fun reinstallDownloadsDriveBackupWithoutOverwritingWithEmptyData() = runBlocking {
        val remoteRepo = ExpenseRepository(InMemoryExpenseStorage(), clockMillis = { 100L })
        remoteRepo.ensureDefaultCategories()
        val remoteEntry = remoteRepo.addTransaction(
            type = TransactionType.CREDIT,
            amountPaise = 500_000L,
            account = AccountType.UPI,
            dateTimeMillis = 100L,
            note = "Salary",
            id = "salary-1",
        )
        val drive = FakeDriveClient(
            initialFileId = "file-1",
            initialJson = BackupCodec.encode(
                BackupPayload(
                    updatedAtMillis = 200L,
                    categories = remoteRepo.listCategories(includeDeleted = true),
                    transactions = remoteRepo.listTransactions(includeDeleted = true),
                ),
            ),
        )

        // Fresh empty install
        val freshRepo = ExpenseRepository(InMemoryExpenseStorage(), clockMillis = { 500L })
        freshRepo.ensureDefaultCategories()
        val coordinator = BackupSyncCoordinator(freshRepo, drive, clockMillis = { 500L })

        val result = coordinator.sync("token-123")
        assertTrue(result is BackupSyncResult.Success)
        assertTrue((result as BackupSyncResult.Success).restoredAnyActiveTransactions)
        assertEquals(listOf(remoteEntry.id), freshRepo.listTransactions().map { it.id })
        assertEquals(500_000L, freshRepo.calculateBalances().upiBalancePaise)
        assertEquals(1, drive.uploadCount)
    }

    @Test
    fun twoPhonesMergeAndDeletionsDoNotResurrect() = runBlocking {
        val phoneARepo = ExpenseRepository(InMemoryExpenseStorage(), clockMillis = { 100L })
        phoneARepo.ensureDefaultCategories()
        val fromA = phoneARepo.addTransaction(
            type = TransactionType.DEBIT,
            amountPaise = 5_000L,
            account = AccountType.CASH,
            dateTimeMillis = 100L,
            categoryId = "cat_tea_snacks",
            note = "tea A",
            id = "a-1",
        )
        val shared = phoneARepo.addTransaction(
            type = TransactionType.DEBIT,
            amountPaise = 10_000L,
            account = AccountType.UPI,
            dateTimeMillis = 110L,
            categoryId = "cat_food",
            note = "lunch",
            id = "shared-1",
        )

        val drive = FakeDriveClient()
        val syncA = BackupSyncCoordinator(phoneARepo, drive, clockMillis = { 200L })
        assertTrue(syncA.sync("tok") is BackupSyncResult.Success)

        // Phone B adds its own entry and deletes shared-1 at a newer timestamp (300ms)
        var phoneBClock = 250L
        val phoneBRepo = ExpenseRepository(InMemoryExpenseStorage(), clockMillis = { phoneBClock })
        phoneBRepo.ensureDefaultCategories()
        val fromB = phoneBRepo.addTransaction(
            type = TransactionType.DEBIT,
            amountPaise = 20_000L,
            account = AccountType.UPI,
            dateTimeMillis = 250L,
            categoryId = "cat_petrol",
            note = "petrol B",
            id = "b-1",
        )
        val syncB = BackupSyncCoordinator(phoneBRepo, drive, clockMillis = { 260L })
        assertTrue(syncB.sync("tok") is BackupSyncResult.Success)
        // Both A and B entries are now on Phone B
        assertEquals(setOf(fromA.id, shared.id, fromB.id), phoneBRepo.listTransactions().map { it.id }.toSet())

        // Delete shared-1 on Phone B and sync
        phoneBClock = 400L
        phoneBRepo.deleteTransaction(shared.id)
        assertTrue(syncB.sync("tok") is BackupSyncResult.Success)

        // Sync Phone A again: shared-1 must NOT come back; a-1 and b-1 both remain!
        assertTrue(syncA.sync("tok") is BackupSyncResult.Success)
        assertEquals(setOf(fromA.id, fromB.id), phoneARepo.listTransactions().map { it.id }.toSet())
        assertTrue(phoneARepo.listTransactions(includeDeleted = true).any { it.id == shared.id && it.deleted })
    }

    @Test
    fun corruptedOrNewerVersionBackupStopsSyncWithoutOverwritingDrive() = runBlocking {
        val repo = ExpenseRepository(InMemoryExpenseStorage())
        repo.ensureDefaultCategories()
        repo.addTransaction(TransactionType.OPENING, 10_000L, AccountType.UPI, 10L)

        val corruptDrive = FakeDriveClient(initialFileId = "f1", initialJson = "{not valid json!!!")
        val corruptResult = BackupSyncCoordinator(repo, corruptDrive).sync("tok")
        assertTrue(corruptResult is BackupSyncResult.Blocked)
        assertEquals(0, corruptDrive.uploadCount)

        val futureJson = """{"schema_version":99,"updated_at":1,"categories":[],"transactions":[]}"""
        val futureDrive = FakeDriveClient(initialFileId = "f2", initialJson = futureJson)
        val futureResult = BackupSyncCoordinator(repo, futureDrive).sync("tok")
        assertTrue(futureResult is BackupSyncResult.Blocked)
        assertEquals(0, futureDrive.uploadCount)
    }

    @Test
    fun offlineDownloadErrorDoesNotUploadOrEraseLocalData() = runBlocking {
        val repo = ExpenseRepository(InMemoryExpenseStorage())
        repo.ensureDefaultCategories()
        val opening = repo.addTransaction(TransactionType.OPENING, 100_000L, AccountType.UPI, 10L)

        val offlineDrive = FakeDriveClient(forceDownloadError = "No internet")
        val result = BackupSyncCoordinator(repo, offlineDrive).sync("tok")
        assertTrue(result is BackupSyncResult.Error)
        assertEquals(0, offlineDrive.uploadCount)
        assertEquals(listOf(opening.id), repo.listTransactions().map { it.id })
        assertFalse(repo.listTransactions().isEmpty())
    }

    @Test
    fun extractAllJsonIdsFindsMultipleDuplicateBackupFiles() {
        val response = """
            {"files":[
              {"id":"id-newest","name":"expense_backup.json","modifiedTime":"2026-12-25T15:00:00Z"},
              {"id":"id-duplicate-older","name":"expense_backup.json","modifiedTime":"2026-12-25T14:55:00Z"},
              {"id":"id-newest","name":"expense_backup.json"}
            ]}
        """.trimIndent()
        val ids = com.jenil.expensetracker.services.HttpGoogleDriveClient.extractAllJsonIds(response)
        assertEquals(listOf("id-newest", "id-duplicate-older"), ids)
    }
}

private class FakeDriveClient(
    initialFileId: String? = null,
    initialJson: String? = null,
    private val forceDownloadError: String? = null,
) : DriveRemoteClient {
    private var fileId: String? = initialFileId
    private var json: String? = initialJson
    var uploadCount = 0

    override suspend fun downloadBackup(accessToken: String): DriveDownloadResult {
        if (forceDownloadError != null) return DriveDownloadResult.OfflineOrError(forceDownloadError)
        val id = fileId
        val body = json
        return if (id != null && body != null) {
            DriveDownloadResult.Found(id, body)
        } else {
            DriveDownloadResult.NotFound
        }
    }

    override suspend fun uploadBackup(
        accessToken: String,
        json: String,
        existingFileId: String?,
    ): DriveUploadResult {
        uploadCount++
        val id = existingFileId ?: "drive-file-1"
        this.fileId = id
        this.json = json
        return DriveUploadResult.Success(id)
    }

    override suspend fun deleteBackup(accessToken: String): DriveDeleteResult {
        if (forceDownloadError != null) return DriveDeleteResult.OfflineOrError(forceDownloadError)
        fileId = null
        json = null
        return DriveDeleteResult.Deleted
    }
}
