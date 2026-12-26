package com.jenil.expensetracker.domain

const val BACKUP_FILE_NAME = "expense_backup.json"
const val BACKUP_SCHEMA_VERSION = 3

/** Serialized contents of `expense_backup.json` stored in Google Drive `appDataFolder`. */
data class BackupPayload(
    val schemaVersion: Int = BACKUP_SCHEMA_VERSION,
    val updatedAtMillis: Long,
    val categories: List<Category>,
    val transactions: List<ExpenseTransaction>,
    val recurringBills: List<RecurringBill> = emptyList(),
)

/** Result of decoding a downloaded backup file. */
sealed interface BackupParseResult {
    data class Ok(val payload: BackupPayload) : BackupParseResult
    data class NewerVersion(val foundVersion: Int) : BackupParseResult
    data class Corrupted(val reason: String) : BackupParseResult
}

/**
 * Merges local and remote backups by `id`, where the newer `updatedAtMillis` wins.
 * On an exact timestamp tie, `deleted = true` wins so deletions never resurrect.
 */
object BackupMerger {
    fun merge(
        local: BackupPayload,
        remote: BackupPayload,
        mergedAtMillis: Long = maxOf(local.updatedAtMillis, remote.updatedAtMillis),
    ): BackupPayload {
        val mergedCategories = linkedMapOf<String, Category>()
        for (cat in remote.categories) {
            mergedCategories[cat.id] = cat
        }
        for (cat in local.categories) {
            val existing = mergedCategories[cat.id]
            mergedCategories[cat.id] = if (existing == null) cat else pickNewerCategory(existing, cat)
        }

        val mergedTransactions = linkedMapOf<String, ExpenseTransaction>()
        for (tx in remote.transactions) {
            mergedTransactions[tx.id] = tx
        }
        for (tx in local.transactions) {
            val existing = mergedTransactions[tx.id]
            mergedTransactions[tx.id] = if (existing == null) tx else pickNewerTransaction(existing, tx)
        }

        val mergedBills = linkedMapOf<String, RecurringBill>()
        for (bill in remote.recurringBills) {
            mergedBills[bill.id] = bill
        }
        for (bill in local.recurringBills) {
            val existing = mergedBills[bill.id]
            mergedBills[bill.id] = if (existing == null) bill else pickNewerBill(existing, bill)
        }

        return BackupPayload(
            schemaVersion = BACKUP_SCHEMA_VERSION,
            updatedAtMillis = mergedAtMillis,
            categories = mergedCategories.values.toList(),
            transactions = mergedTransactions.values.toList(),
            recurringBills = mergedBills.values.toList(),
        )
    }

    private fun pickNewerCategory(a: Category, b: Category): Category = when {
        b.updatedAtMillis > a.updatedAtMillis -> b
        a.updatedAtMillis > b.updatedAtMillis -> a
        b.deleted && !a.deleted -> b
        else -> a
    }

    private fun pickNewerTransaction(a: ExpenseTransaction, b: ExpenseTransaction): ExpenseTransaction = when {
        b.updatedAtMillis > a.updatedAtMillis -> b
        a.updatedAtMillis > b.updatedAtMillis -> a
        b.deleted && !a.deleted -> b
        else -> a
    }

    private fun pickNewerBill(a: RecurringBill, b: RecurringBill): RecurringBill = when {
        b.updatedAtMillis > a.updatedAtMillis -> b
        a.updatedAtMillis > b.updatedAtMillis -> a
        b.deleted && !a.deleted -> b
        else -> a
    }
}

/**
 * Pure Kotlin strict JSON encoder/decoder for [BackupPayload].
 * Preserves full 64-bit `Long` precision (no floating-point `Double`) and works identically
 * on Android and JVM unit tests with zero external JSON libraries.
 */
object BackupCodec {
    fun encode(payload: BackupPayload): String {
        val sb = StringBuilder(256)
        sb.append('{')
        sb.append("\"schema_version\":").append(payload.schemaVersion).append(',')
        sb.append("\"updated_at\":").append(payload.updatedAtMillis).append(',')
        sb.append("\"categories\":[")
        payload.categories.forEachIndexed { idx, cat ->
            if (idx > 0) sb.append(',')
            sb.append('{')
            sb.append("\"id\":").appendJsonString(cat.id).append(',')
            sb.append("\"name\":").appendJsonString(cat.name).append(',')
            sb.append("\"updated_at\":").append(cat.updatedAtMillis).append(',')
            sb.append("\"deleted\":").append(cat.deleted)
            sb.append('}')
        }
        sb.append("],\"transactions\":[")
        payload.transactions.forEachIndexed { idx, tx ->
            if (idx > 0) sb.append(',')
            sb.append('{')
            sb.append("\"id\":").appendJsonString(tx.id).append(',')
            sb.append("\"type\":").appendJsonString(tx.type.dbValue).append(',')
            sb.append("\"amount_paise\":").append(tx.amountPaise).append(',')
            sb.append("\"account\":").appendJsonString(tx.account.dbValue).append(',')
            sb.append("\"to_account\":").appendJsonNullableString(tx.toAccount?.dbValue).append(',')
            sb.append("\"category_id\":").appendJsonNullableString(tx.categoryId).append(',')
            sb.append("\"note\":").appendJsonNullableString(tx.note).append(',')
            sb.append("\"date_time\":").append(tx.dateTimeMillis).append(',')
            sb.append("\"created_at\":").append(tx.createdAtMillis).append(',')
            sb.append("\"updated_at\":").append(tx.updatedAtMillis).append(',')
            sb.append("\"deleted\":").append(tx.deleted).append(',')
            sb.append("\"receipt_photo_name\":").appendJsonNullableString(tx.receiptPhotoName).append(',')
            sb.append("\"location_name\":").appendJsonNullableString(tx.locationName).append(',')
            sb.append("\"latitude\":").append(tx.latitude ?: "null").append(',')
            sb.append("\"longitude\":").append(tx.longitude ?: "null")
            sb.append('}')
        }
        sb.append("],\"recurring_bills\":[")
        payload.recurringBills.forEachIndexed { idx, bill ->
            if (idx > 0) sb.append(',')
            sb.append('{')
            sb.append("\"id\":").appendJsonString(bill.id).append(',')
            sb.append("\"name\":").appendJsonString(bill.name).append(',')
            sb.append("\"amount_paise\":").append(bill.amountPaise).append(',')
            sb.append("\"account\":").appendJsonString(bill.account.dbValue).append(',')
            sb.append("\"category_id\":").appendJsonString(bill.categoryId).append(',')
            sb.append("\"repeat_months\":").append(bill.repeatMonths).append(',')
            sb.append("\"next_due_epoch_day\":").append(bill.nextDueEpochDay).append(',')
            sb.append("\"note\":").appendJsonNullableString(bill.note).append(',')
            sb.append("\"updated_at\":").append(bill.updatedAtMillis).append(',')
            sb.append("\"deleted\":").append(bill.deleted)
            sb.append('}')
        }
        sb.append("]}")
        return sb.toString()
    }

    fun decode(json: String): BackupParseResult {
        if (json.isBlank()) return BackupParseResult.Corrupted("Backup file is empty.")
        return try {
            val root = JsonReader(json).parseValue() as? Map<*, *>
                ?: return BackupParseResult.Corrupted("Backup root is not a JSON object.")

            val schemaVersion = root.requireLong("schema_version")
            if (schemaVersion > BACKUP_SCHEMA_VERSION.toLong()) {
                return BackupParseResult.NewerVersion(schemaVersion.toInt())
            }
            if (schemaVersion < 1L) {
                return BackupParseResult.Corrupted("Invalid schema_version: $schemaVersion")
            }

            val updatedAt = root.requireLong("updated_at")
            val rawCategories = root["categories"] as? List<*>
                ?: return BackupParseResult.Corrupted("Missing categories list.")
            val rawTransactions = root["transactions"] as? List<*>
                ?: return BackupParseResult.Corrupted("Missing transactions list.")

            val categories = rawCategories.map { item ->
                val obj = item as? Map<*, *>
                    ?: return BackupParseResult.Corrupted("Invalid category object.")
                Category(
                    id = obj.requireString("id"),
                    name = obj.requireString("name"),
                    updatedAtMillis = obj.requireLong("updated_at"),
                    deleted = obj.requireBoolean("deleted"),
                )
            }

            val transactions = rawTransactions.map { item ->
                val obj = item as? Map<*, *>
                    ?: return BackupParseResult.Corrupted("Invalid transaction object.")
                val type = TransactionType.fromDbValue(obj.requireString("type"))
                val amountPaise = obj.requireLong("amount_paise")
                if (amountPaise < 0L) {
                    return BackupParseResult.Corrupted("Negative amount_paise in backup.")
                }
                val entry = ExpenseTransaction(
                    id = obj.requireString("id"),
                    type = type,
                    amountPaise = amountPaise,
                    account = AccountType.fromDbValue(obj.requireString("account")),
                    toAccount = obj.optionalString("to_account")?.let(AccountType::fromDbValue),
                    categoryId = obj.optionalString("category_id"),
                    note = obj.optionalString("note"),
                    dateTimeMillis = obj.requireLong("date_time"),
                    createdAtMillis = obj.requireLong("created_at"),
                    updatedAtMillis = obj.requireLong("updated_at"),
                    deleted = obj.requireBoolean("deleted"),
                    receiptPhotoName = obj.optionalString("receipt_photo_name"),
                    locationName = obj.optionalString("location_name"),
                    latitude = obj.optionalDouble("latitude"),
                    longitude = obj.optionalDouble("longitude"),
                )
                EntryValidator.requireValid(entry)
                entry
            }

            val rawBills = root["recurring_bills"] as? List<*> ?: emptyList<Any?>()
            val recurringBills = rawBills.map { item ->
                val obj = item as? Map<*, *>
                    ?: return BackupParseResult.Corrupted("Invalid recurring bill object.")
                val amountPaise = obj.requireLong("amount_paise")
                val repeatMonths = obj.requireLong("repeat_months")
                if (amountPaise < 0L || repeatMonths < 1L) {
                    return BackupParseResult.Corrupted("Invalid recurring bill amount or repeat_months.")
                }
                RecurringBill(
                    id = obj.requireString("id"),
                    name = obj.requireString("name"),
                    amountPaise = amountPaise,
                    account = AccountType.fromDbValue(obj.requireString("account")),
                    categoryId = obj.requireString("category_id"),
                    repeatMonths = repeatMonths.toInt(),
                    nextDueEpochDay = obj.requireLong("next_due_epoch_day"),
                    note = obj.optionalString("note"),
                    updatedAtMillis = obj.requireLong("updated_at"),
                    deleted = obj.requireBoolean("deleted"),
                )
            }

            BackupParseResult.Ok(
                BackupPayload(
                    schemaVersion = schemaVersion.toInt(),
                    updatedAtMillis = updatedAt,
                    categories = categories,
                    transactions = transactions,
                    recurringBills = recurringBills,
                ),
            )
        } catch (e: Exception) {
            BackupParseResult.Corrupted(e.message ?: "Malformed JSON backup.")
        }
    }

    private fun StringBuilder.appendJsonNullableString(value: String?): StringBuilder =
        if (value == null) append("null") else appendJsonString(value)

    private fun StringBuilder.appendJsonString(value: String): StringBuilder {
        append('"')
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
        return this
    }

    private fun Map<*, *>.requireString(key: String): String {
        val v = this[key]
        require(v is String) { "Missing or invalid string field '$key'." }
        return v
    }

    private fun Map<*, *>.optionalString(key: String): String? {
        if (!containsKey(key) || this[key] == null) return null
        val v = this[key]
        require(v is String) { "Invalid optional string field '$key'." }
        return v
    }

    private fun Map<*, *>.requireLong(key: String): Long {
        val v = this[key]
        require(v is Long) { "Missing or invalid integer field '$key'." }
        return v
    }

    private fun Map<*, *>.optionalDouble(key: String): Double? {
        if (!containsKey(key) || this[key] == null) return null
        return when (val v = this[key]) {
            is Double -> v.takeIf { it.isFinite() }
            is Long -> v.toDouble()
            else -> throw IllegalArgumentException("Invalid decimal field '$key'.")
        }
    }

    private fun Map<*, *>.requireBoolean(key: String): Boolean {
        val v = this[key]
        require(v is Boolean) { "Missing or invalid boolean field '$key'." }
        return v
    }

    private class JsonReader(private val text: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            val value = readAny()
            skipWhitespace()
            require(pos == text.length) { "Unexpected trailing content at index $pos." }
            return value
        }

        private fun readAny(): Any? {
            skipWhitespace()
            require(pos < text.length) { "Unexpected end of JSON." }
            return when (text[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                '-', in '0'..'9' -> readNumber()
                else -> throw IllegalArgumentException("Unexpected character '${text[pos]}' at index $pos.")
            }
        }

        private fun readObject(): Map<String, Any?> {
            expect('{')
            val map = linkedMapOf<String, Any?>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                val key = readString()
                skipWhitespace()
                expect(':')
                val value = readAny()
                map[key] = value
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at index $pos.")
                }
            }
        }

        private fun readArray(): List<Any?> {
            expect('[')
            val list = mutableListOf<Any?>()
            skipWhitespace()
            if (peek() == ']') {
                pos++
                return list
            }
            while (true) {
                list += readAny()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at index $pos.")
                }
            }
        }

        private fun readString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < text.length) {
                val ch = text[pos++]
                if (ch == '"') return sb.toString()
                if (ch == '\\') {
                    require(pos < text.length) { "Unterminated escape sequence." }
                    when (val esc = text[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            require(pos + 4 <= text.length) { "Invalid unicode escape." }
                            val hex = text.substring(pos, pos + 4)
                            pos += 4
                            sb.append(hex.toInt(16).toChar())
                        }
                        else -> throw IllegalArgumentException("Invalid escape '\\$esc'.")
                    }
                } else {
                    sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string literal.")
        }

        private fun readNumber(): Number {
            val start = pos
            if (peek() == '-') pos++
            require(pos < text.length && text[pos].isDigit()) { "Invalid number at index $start." }
            while (pos < text.length && text[pos].isDigit()) pos++
            var isDecimal = false
            if (peek() == '.') {
                isDecimal = true
                pos++
                require(pos < text.length && text[pos].isDigit()) { "Invalid decimal at index $start." }
                while (pos < text.length && text[pos].isDigit()) pos++
            }
            if (peek() == 'e' || peek() == 'E') {
                isDecimal = true
                pos++
                if (peek() == '+' || peek() == '-') pos++
                require(pos < text.length && text[pos].isDigit()) { "Invalid exponent at index $start." }
                while (pos < text.length && text[pos].isDigit()) pos++
            }
            val token = text.substring(start, pos)
            return if (isDecimal) token.toDouble() else token.toLong()
        }

        private fun <T> readLiteral(literal: String, value: T): T {
            require(text.startsWith(literal, pos)) { "Expected '$literal' at index $pos." }
            pos += literal.length
            return value
        }

        private fun expect(expected: Char) {
            require(pos < text.length && text[pos] == expected) {
                "Expected '$expected' at index $pos."
            }
            pos++
        }

        private fun peek(): Char? = if (pos < text.length) text[pos] else null

        private fun skipWhitespace() {
            while (pos < text.length && text[pos] in charArrayOf(' ', '\n', '\r', '\t')) pos++
        }
    }
}
