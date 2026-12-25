package com.jenil.expensetracker.services

import com.jenil.expensetracker.data.ExpenseRepository
import com.jenil.expensetracker.domain.BACKUP_FILE_NAME
import com.jenil.expensetracker.domain.BACKUP_SCHEMA_VERSION
import com.jenil.expensetracker.domain.BackupCodec
import com.jenil.expensetracker.domain.BackupMerger
import com.jenil.expensetracker.domain.BackupParseResult
import com.jenil.expensetracker.domain.BackupPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException

/** Outcome of downloading `expense_backup.json` from Google Drive `appDataFolder`. */
sealed interface DriveDownloadResult {
    data class Found(val fileId: String, val content: String) : DriveDownloadResult
    data object NotFound : DriveDownloadResult
    data object Unauthorized : DriveDownloadResult
    data class OfflineOrError(val message: String) : DriveDownloadResult
}

/** Outcome of uploading `expense_backup.json` to Google Drive `appDataFolder`. */
sealed interface DriveUploadResult {
    data class Success(val fileId: String) : DriveUploadResult
    data object Unauthorized : DriveUploadResult
    data class OfflineOrError(val message: String) : DriveUploadResult
}

/** Outcome of deleting `expense_backup.json` from Google Drive `appDataFolder`. */
sealed interface DriveDeleteResult {
    data object Deleted : DriveDeleteResult
    data object Unauthorized : DriveDeleteResult
    data class OfflineOrError(val message: String) : DriveDeleteResult
}

/** Abstract Drive remote contract so sync & safety rules are JVM unit-testable. */
interface DriveRemoteClient {
    suspend fun downloadBackup(accessToken: String): DriveDownloadResult
    suspend fun uploadBackup(accessToken: String, json: String, existingFileId: String?): DriveUploadResult
    suspend fun deleteBackup(accessToken: String): DriveDeleteResult
}

/** Result returned by [BackupSyncCoordinator.sync]. */
sealed interface BackupSyncResult {
    data class Success(
        val syncedAtMillis: Long,
        val restoredAnyActiveTransactions: Boolean,
    ) : BackupSyncResult

    data object Unauthorized : BackupSyncResult
    data class Blocked(val message: String) : BackupSyncResult
    data class Error(val message: String) : BackupSyncResult
}

/**
 * Pure REST v3 Google Drive client restricted strictly to `appDataFolder`.
 * Zero extra SDK bloat; uses built-in `HttpURLConnection`.
 */
class HttpGoogleDriveClient : DriveRemoteClient {

    override suspend fun downloadBackup(accessToken: String): DriveDownloadResult = withContext(Dispatchers.IO) {
        try {
            val fileIds = when (val lookup = findAllBackupFileIds(accessToken)) {
                is LookupResult.Found -> lookup.fileIds
                LookupResult.Unauthorized -> return@withContext DriveDownloadResult.Unauthorized
                is LookupResult.Error -> return@withContext DriveDownloadResult.OfflineOrError(lookup.message)
            }
            val fileId = fileIds.firstOrNull() ?: return@withContext DriveDownloadResult.NotFound

            val conn = openConnection("https://www.googleapis.com/drive/v3/files/$fileId?alt=media", "GET", accessToken)
            try {
                when (val code = conn.responseCode) {
                    in 200..299 -> {
                        val content = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        DriveDownloadResult.Found(fileId = fileId, content = content)
                    }
                    401 -> DriveDownloadResult.Unauthorized
                    404 -> DriveDownloadResult.NotFound
                    else -> DriveDownloadResult.OfflineOrError("Drive download failed (HTTP $code).")
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: UnknownHostException) {
            DriveDownloadResult.OfflineOrError("No internet connection. Will sync later.")
        } catch (e: IOException) {
            DriveDownloadResult.OfflineOrError(e.localizedMessage ?: "Network error. Will sync later.")
        }
    }

    override suspend fun uploadBackup(
        accessToken: String,
        json: String,
        existingFileId: String?,
    ): DriveUploadResult = withContext(Dispatchers.IO) {
        try {
            if (existingFileId != null) {
                val url = "https://www.googleapis.com/upload/drive/v3/files/$existingFileId?uploadType=media&fields=id"
                val conn = openConnection(url, "PATCH", accessToken).apply {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
                try {
                    conn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    val code = conn.responseCode
                    return@withContext when (code) {
                        in 200..299 -> DriveUploadResult.Success(existingFileId)
                        401 -> DriveUploadResult.Unauthorized
                        else -> DriveUploadResult.OfflineOrError("Drive upload failed (HTTP $code).")
                    }
                } finally {
                    conn.disconnect()
                }
            }

            val boundary = "expense_tracker_boundary_${System.currentTimeMillis()}"
            val metadata = """{"name":"$BACKUP_FILE_NAME","parents":["appDataFolder"]}"""
            val body = buildString {
                append("--$boundary\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(metadata)
                append("\r\n--$boundary\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(json)
                append("\r\n--$boundary--\r\n")
            }

            val url = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id"
            val conn = openConnection(url, "POST", accessToken).apply {
                doOutput = true
                setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            }
            try {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                when (val code = conn.responseCode) {
                    in 200..299 -> {
                        val response = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        val createdId = extractJsonId(response) ?: ""
                        DriveUploadResult.Success(createdId)
                    }
                    401 -> DriveUploadResult.Unauthorized
                    else -> DriveUploadResult.OfflineOrError("Drive upload failed (HTTP $code).")
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: UnknownHostException) {
            DriveUploadResult.OfflineOrError("No internet connection. Will sync later.")
        } catch (e: IOException) {
            DriveUploadResult.OfflineOrError(e.localizedMessage ?: "Network error. Will sync later.")
        }
    }

    override suspend fun deleteBackup(accessToken: String): DriveDeleteResult = withContext(Dispatchers.IO) {
        try {
            // Delete ALL files inside this app's private appDataFolder (including any duplicate
            // expense_backup.json copies created if two phones uploaded simultaneously).
            var attempts = 0
            while (attempts < 3) {
                attempts++
                val fileIds = when (val lookup = findAllBackupFileIds(accessToken)) {
                    is LookupResult.Found -> lookup.fileIds
                    LookupResult.Unauthorized -> return@withContext DriveDeleteResult.Unauthorized
                    is LookupResult.Error -> return@withContext DriveDeleteResult.OfflineOrError(lookup.message)
                }
                if (fileIds.isEmpty()) {
                    return@withContext DriveDeleteResult.Deleted
                }
                for (fileId in fileIds) {
                    val conn = openConnection("https://www.googleapis.com/drive/v3/files/$fileId", "DELETE", accessToken)
                    try {
                        when (val code = conn.responseCode) {
                            in 200..299, 404 -> Unit
                            401 -> return@withContext DriveDeleteResult.Unauthorized
                            else -> return@withContext DriveDeleteResult.OfflineOrError("Could not delete Drive backup (HTTP $code).")
                        }
                    } finally {
                        conn.disconnect()
                    }
                }
            }
            // Final verification: ensure Drive appDataFolder is actually empty.
            when (val verify = findAllBackupFileIds(accessToken)) {
                is LookupResult.Found -> if (verify.fileIds.isEmpty()) {
                    DriveDeleteResult.Deleted
                } else {
                    DriveDeleteResult.OfflineOrError("Some backup files could not be removed from Google Drive. Please try again.")
                }
                LookupResult.Unauthorized -> DriveDeleteResult.Unauthorized
                is LookupResult.Error -> DriveDeleteResult.OfflineOrError(verify.message)
            }
        } catch (_: UnknownHostException) {
            DriveDeleteResult.OfflineOrError("No internet connection. Connect to delete Drive backup too.")
        } catch (e: IOException) {
            DriveDeleteResult.OfflineOrError(e.localizedMessage ?: "Network error while deleting Drive backup.")
        }
    }

    private fun findAllBackupFileIds(accessToken: String): LookupResult {
        // List without a `q` parameter so duplicate/trashed files and URL-encoding quirks can never hide a backup.
        val url = "https://www.googleapis.com/drive/v3/files" +
            "?spaces=appDataFolder&pageSize=100&orderBy=modifiedTime%20desc&fields=files(id,name,modifiedTime)"
        val conn = openConnection(url, "GET", accessToken)
        return try {
            when (val code = conn.responseCode) {
                in 200..299 -> {
                    val response = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    LookupResult.Found(extractAllJsonIds(response))
                }
                401 -> LookupResult.Unauthorized
                else -> LookupResult.Error("Drive lookup failed (HTTP $code).")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun openConnection(url: String, method: String, accessToken: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }

    private fun extractJsonId(json: String): String? = extractAllJsonIds(json).firstOrNull()

    private sealed interface LookupResult {
        data class Found(val fileIds: List<String>) : LookupResult
        data object Unauthorized : LookupResult
        data class Error(val message: String) : LookupResult
    }

    internal companion object {
        private val ID_REGEX = Regex("\"id\"\\s*:\\s*\"([^\"]+)\"")

        internal fun extractAllJsonIds(json: String): List<String> =
            ID_REGEX.findAll(json)
                .mapNotNull { it.groupValues.getOrNull(1)?.takeIf { id -> id.isNotBlank() } }
                .distinct()
                .toList()
    }
}

/**
 * Coordinates the exact 4-step safe sync algorithm from Section 7 (Phase 6):
 * 1. Download remote `expense_backup.json` first (never overwrite blindly with empty local data!)
 * 2. Stop safely if the remote file is damaged or from a newer `schema_version`
 * 3. Merge by `id` (newer `updated_at` wins; deleted rows are kept) and save locally
 * 4. Upload the merged result back to Drive
 */
class BackupSyncCoordinator(
    private val repository: ExpenseRepository,
    private val remoteClient: DriveRemoteClient,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun sync(accessToken: String): BackupSyncResult {
        val now = clockMillis()
        val download = remoteClient.downloadBackup(accessToken)
        val localPayload = BackupPayload(
            schemaVersion = BACKUP_SCHEMA_VERSION,
            updatedAtMillis = now,
            categories = repository.listCategories(includeDeleted = true),
            transactions = repository.listTransactions(includeDeleted = true),
        )

        val remoteFileId: String?
        val mergedPayload: BackupPayload

        when (download) {
            is DriveDownloadResult.Found -> {
                when (val parsed = BackupCodec.decode(download.content)) {
                    is BackupParseResult.Ok -> {
                        remoteFileId = download.fileId
                        mergedPayload = BackupMerger.merge(
                            local = localPayload,
                            remote = parsed.payload,
                            mergedAtMillis = now,
                        )
                    }
                    is BackupParseResult.NewerVersion -> {
                        return BackupSyncResult.Blocked(
                            "Your Drive backup is from a newer version of the app (v${parsed.foundVersion}). Update the app before syncing.",
                        )
                    }
                    is BackupParseResult.Corrupted -> {
                        return BackupSyncResult.Blocked(
                            "Your Drive backup file looks damaged (${parsed.reason}). Sync stopped so nothing was overwritten.",
                        )
                    }
                }
            }
            DriveDownloadResult.NotFound -> {
                remoteFileId = null
                mergedPayload = localPayload
            }
            DriveDownloadResult.Unauthorized -> return BackupSyncResult.Unauthorized
            is DriveDownloadResult.OfflineOrError -> return BackupSyncResult.Error(download.message)
        }

        // Save merged data on phone before uploading.
        repository.replaceAllData(
            categories = mergedPayload.categories,
            transactions = mergedPayload.transactions,
        )

        val hasAnyActiveTransactions = mergedPayload.transactions.any { !it.deleted }

        // If nothing exists on either phone or Drive yet (brand-new install before First setup),
        // don't upload an empty file unnecessarily.
        if (remoteFileId == null && mergedPayload.transactions.isEmpty()) {
            return BackupSyncResult.Success(
                syncedAtMillis = now,
                restoredAnyActiveTransactions = false,
            )
        }

        val encoded = BackupCodec.encode(mergedPayload)
        return when (val upload = remoteClient.uploadBackup(accessToken, encoded, remoteFileId)) {
            is DriveUploadResult.Success -> BackupSyncResult.Success(
                syncedAtMillis = now,
                restoredAnyActiveTransactions = hasAnyActiveTransactions,
            )
            DriveUploadResult.Unauthorized -> BackupSyncResult.Unauthorized
            is DriveUploadResult.OfflineOrError -> BackupSyncResult.Error(upload.message)
        }
    }
}
