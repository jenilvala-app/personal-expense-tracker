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

/** Metadata entry for a file inside Google Drive `appDataFolder`. */
internal data class DriveAppDataFile(val id: String, val name: String)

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

/** Outcome of deleting files from Google Drive `appDataFolder`. */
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

    // Optional binary sync for receipt bill photos inside the same hidden appDataFolder.
    suspend fun listFileNames(accessToken: String): Map<String, String> = emptyMap()
    suspend fun uploadBinaryFile(accessToken: String, fileName: String, bytes: ByteArray, mimeType: String): Boolean = false
    suspend fun downloadBinaryFile(accessToken: String, fileId: String): ByteArray? = null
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

/** Local photo storage hook passed to [BackupSyncCoordinator] so tests stay pure JVM. */
interface ReceiptPhotoStore {
    fun exists(fileName: String): Boolean
    fun readBytes(fileName: String): ByteArray?
    fun writeBytes(fileName: String, bytes: ByteArray)
}

/**
 * Pure REST v3 Google Drive client restricted strictly to `appDataFolder`.
 * Zero extra SDK bloat; uses built-in `HttpURLConnection`.
 */
class HttpGoogleDriveClient : DriveRemoteClient {

    override suspend fun downloadBackup(accessToken: String): DriveDownloadResult = withContext(Dispatchers.IO) {
        try {
            val files = when (val lookup = listAppDataFiles(accessToken)) {
                is LookupResult.Found -> lookup.files
                LookupResult.Unauthorized -> return@withContext DriveDownloadResult.Unauthorized
                is LookupResult.Error -> return@withContext DriveDownloadResult.OfflineOrError(lookup.message)
            }
            // Match ONLY expense_backup.json so receipt_*.jpg photos are never parsed as JSON!
            val backupFile = files.firstOrNull { it.name == BACKUP_FILE_NAME }
                ?: return@withContext DriveDownloadResult.NotFound

            val conn = openConnection("https://www.googleapis.com/drive/v3/files/${backupFile.id}?alt=media", "GET", accessToken)
            try {
                when (val code = conn.responseCode) {
                    in 200..299 -> {
                        val content = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        DriveDownloadResult.Found(fileId = backupFile.id, content = content)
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
                    return@withContext when (val code = conn.responseCode) {
                        in 200..299 -> DriveUploadResult.Success(existingFileId)
                        401 -> DriveUploadResult.Unauthorized
                        else -> DriveUploadResult.OfflineOrError("Drive upload failed (HTTP $code).")
                    }
                } finally {
                    conn.disconnect()
                }
            }

            uploadMultipart(
                accessToken = accessToken,
                fileName = BACKUP_FILE_NAME,
                mimeType = "application/json; charset=UTF-8",
                bytes = json.toByteArray(Charsets.UTF_8),
            )
        } catch (_: UnknownHostException) {
            DriveUploadResult.OfflineOrError("No internet connection. Will sync later.")
        } catch (e: IOException) {
            DriveUploadResult.OfflineOrError(e.localizedMessage ?: "Network error. Will sync later.")
        }
    }

    override suspend fun deleteBackup(accessToken: String): DriveDeleteResult = withContext(Dispatchers.IO) {
        try {
            // Delete ALL files inside this app's private appDataFolder (backups + duplicate copies + receipt photos).
            var attempts = 0
            while (attempts < 3) {
                attempts++
                val files = when (val lookup = listAppDataFiles(accessToken)) {
                    is LookupResult.Found -> lookup.files
                    LookupResult.Unauthorized -> return@withContext DriveDeleteResult.Unauthorized
                    is LookupResult.Error -> return@withContext DriveDeleteResult.OfflineOrError(lookup.message)
                }
                if (files.isEmpty()) {
                    return@withContext DriveDeleteResult.Deleted
                }
                for (file in files) {
                    val conn = openConnection("https://www.googleapis.com/drive/v3/files/${file.id}", "DELETE", accessToken)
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
            when (val verify = listAppDataFiles(accessToken)) {
                is LookupResult.Found -> if (verify.files.isEmpty()) {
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

    override suspend fun listFileNames(accessToken: String): Map<String, String> = withContext(Dispatchers.IO) {
        when (val lookup = listAppDataFiles(accessToken)) {
            is LookupResult.Found -> lookup.files.associate { it.name to it.id }
            else -> emptyMap()
        }
    }

    override suspend fun uploadBinaryFile(
        accessToken: String,
        fileName: String,
        bytes: ByteArray,
        mimeType: String,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            uploadMultipart(accessToken, fileName, mimeType, bytes) is DriveUploadResult.Success
        }.getOrDefault(false)
    }

    override suspend fun downloadBinaryFile(accessToken: String, fileId: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = openConnection("https://www.googleapis.com/drive/v3/files/$fileId?alt=media", "GET", accessToken)
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.use { it.readBytes() }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun uploadMultipart(
        accessToken: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): DriveUploadResult {
        val boundary = "expense_tracker_boundary_${System.currentTimeMillis()}"
        val header = buildString {
            append("--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append("""{"name":"$fileName","parents":["appDataFolder"]}""")
            append("\r\n--$boundary\r\n")
            append("Content-Type: $mimeType\r\n\r\n")
        }.toByteArray(Charsets.UTF_8)
        val footer = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)

        val url = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id"
        val conn = openConnection(url, "POST", accessToken).apply {
            doOutput = true
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        }
        return try {
            conn.outputStream.use { out ->
                out.write(header)
                out.write(bytes)
                out.write(footer)
            }
            when (val code = conn.responseCode) {
                in 200..299 -> {
                    val response = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val createdId = extractAllJsonIds(response).firstOrNull() ?: ""
                    DriveUploadResult.Success(createdId)
                }
                401 -> DriveUploadResult.Unauthorized
                else -> DriveUploadResult.OfflineOrError("Drive upload failed (HTTP $code).")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun listAppDataFiles(accessToken: String): LookupResult {
        val url = "https://www.googleapis.com/drive/v3/files" +
            "?spaces=appDataFolder&pageSize=100&orderBy=modifiedTime%20desc&fields=files(id,name,modifiedTime)"
        val conn = openConnection(url, "GET", accessToken)
        return try {
            when (val code = conn.responseCode) {
                in 200..299 -> {
                    val response = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    LookupResult.Found(extractAppDataFiles(response))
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
            readTimeout = 25_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }

    private sealed interface LookupResult {
        data class Found(val files: List<DriveAppDataFile>) : LookupResult
        data object Unauthorized : LookupResult
        data class Error(val message: String) : LookupResult
    }

    internal companion object {
        private val FILE_OBJ_REGEX = Regex("\\{[^{}]*\"id\"\\s*:\\s*\"([^\"]+)\"[^{}]*\\}")
        private val NAME_REGEX = Regex("\"name\"\\s*:\\s*\"([^\"]+)\"")
        private val ID_REGEX = Regex("\"id\"\\s*:\\s*\"([^\"]+)\"")

        internal fun extractAppDataFiles(json: String): List<DriveAppDataFile> {
            val seen = mutableSetOf<String>()
            val result = mutableListOf<DriveAppDataFile>()
            for (match in FILE_OBJ_REGEX.findAll(json)) {
                val id = match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() } ?: continue
                if (!seen.add(id)) continue
                val name = NAME_REGEX.find(match.value)?.groupValues?.getOrNull(1).orEmpty()
                result += DriveAppDataFile(id = id, name = name)
            }
            return result
        }

        internal fun extractAllJsonIds(json: String): List<String> =
            ID_REGEX.findAll(json)
                .mapNotNull { it.groupValues.getOrNull(1)?.takeIf { id -> id.isNotBlank() } }
                .distinct()
                .toList()
    }
}

/**
 * Coordinates the exact 4-step safe sync algorithm from Section 7 (Phase 6),
 * plus best-effort binary sync for bill photos (`bill_*.jpg`) in `appDataFolder`.
 */
class BackupSyncCoordinator(
    private val repository: ExpenseRepository,
    private val remoteClient: DriveRemoteClient,
    private val photoStore: ReceiptPhotoStore? = null,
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
            recurringBills = repository.listRecurringBills(includeDeleted = true),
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

        repository.replaceAllData(
            categories = mergedPayload.categories,
            transactions = mergedPayload.transactions,
            recurringBills = mergedPayload.recurringBills,
        )

        val hasAnyActiveTransactions = mergedPayload.transactions.any { !it.deleted } ||
            mergedPayload.recurringBills.any { !it.deleted }

        if (remoteFileId == null && mergedPayload.transactions.isEmpty() && mergedPayload.recurringBills.isEmpty()) {
            return BackupSyncResult.Success(
                syncedAtMillis = now,
                restoredAnyActiveTransactions = false,
            )
        }

        val encoded = BackupCodec.encode(mergedPayload)
        val uploadResult = when (val upload = remoteClient.uploadBackup(accessToken, encoded, remoteFileId)) {
            is DriveUploadResult.Success -> BackupSyncResult.Success(
                syncedAtMillis = now,
                restoredAnyActiveTransactions = hasAnyActiveTransactions,
            )
            DriveUploadResult.Unauthorized -> return BackupSyncResult.Unauthorized
            is DriveUploadResult.OfflineOrError -> return BackupSyncResult.Error(upload.message)
        }

        // Best-effort sync for bill photos so ledger backup never fails due to a slow image.
        val store = photoStore
        if (store != null) {
            val remoteMap = remoteClient.listFileNames(accessToken)
            val neededPhotos = mergedPayload.transactions
                .filter { !it.deleted && !it.receiptPhotoName.isNullOrBlank() }
                .mapNotNull { it.receiptPhotoName }
                .distinct()
            for (photoName in neededPhotos) {
                val remoteId = remoteMap[photoName]
                val localExists = store.exists(photoName)
                if (localExists && remoteId == null) {
                    val bytes = store.readBytes(photoName)
                    if (bytes != null) {
                        remoteClient.uploadBinaryFile(accessToken, photoName, bytes, "image/jpeg")
                    }
                } else if (!localExists && remoteId != null) {
                    val bytes = remoteClient.downloadBinaryFile(accessToken, remoteId)
                    if (bytes != null) {
                        store.writeBytes(photoName, bytes)
                    }
                }
            }
        }

        return uploadResult
    }
}
