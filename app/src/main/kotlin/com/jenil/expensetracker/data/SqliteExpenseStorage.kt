package com.jenil.expensetracker.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.jenil.expensetracker.data.DatabaseContract.Categories
import com.jenil.expensetracker.data.DatabaseContract.Transactions
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.Category
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.TransactionType

/** SQLite-backed implementation of [ExpenseStorage]. */
class SqliteExpenseStorage(private val dbHelper: ExpenseDatabaseHelper) : ExpenseStorage {

    override fun upsertTransaction(entry: ExpenseTransaction) {
        val values = ContentValues().apply {
            put(Transactions.COL_ID, entry.id)
            put(Transactions.COL_TYPE, entry.type.dbValue)
            put(Transactions.COL_AMOUNT_PAISE, entry.amountPaise)
            put(Transactions.COL_ACCOUNT, entry.account.dbValue)
            if (entry.toAccount != null) {
                put(Transactions.COL_TO_ACCOUNT, entry.toAccount.dbValue)
            } else {
                putNull(Transactions.COL_TO_ACCOUNT)
            }
            if (entry.categoryId != null) {
                put(Transactions.COL_CATEGORY_ID, entry.categoryId)
            } else {
                putNull(Transactions.COL_CATEGORY_ID)
            }
            if (entry.note != null) {
                put(Transactions.COL_NOTE, entry.note)
            } else {
                putNull(Transactions.COL_NOTE)
            }
            put(Transactions.COL_DATE_TIME, entry.dateTimeMillis)
            put(Transactions.COL_CREATED_AT, entry.createdAtMillis)
            put(Transactions.COL_UPDATED_AT, entry.updatedAtMillis)
            put(Transactions.COL_DELETED, if (entry.deleted) 1 else 0)
            if (entry.receiptPhotoName != null) put(Transactions.COL_RECEIPT_PHOTO_NAME, entry.receiptPhotoName) else putNull(Transactions.COL_RECEIPT_PHOTO_NAME)
            if (entry.locationName != null) put(Transactions.COL_LOCATION_NAME, entry.locationName) else putNull(Transactions.COL_LOCATION_NAME)
            if (entry.latitude != null) put(Transactions.COL_LATITUDE, entry.latitude) else putNull(Transactions.COL_LATITUDE)
            if (entry.longitude != null) put(Transactions.COL_LONGITUDE, entry.longitude) else putNull(Transactions.COL_LONGITUDE)
            put(Transactions.COL_SPLIT_OWED_PAISE, entry.splitOwedPaise)
            put(Transactions.COL_SPLIT_SETTLED, if (entry.splitSettled) 1 else 0)
        }
        dbHelper.writableDatabase.insertWithOnConflict(
            Transactions.TABLE,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    override fun findTransactionById(id: String): ExpenseTransaction? {
        dbHelper.readableDatabase.query(
            Transactions.TABLE,
            null,
            "${Transactions.COL_ID} = ?",
            arrayOf(id),
            null,
            null,
            null,
            "1",
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.readTransaction() else null
        }
    }

    override fun getAllTransactions(includeDeleted: Boolean): List<ExpenseTransaction> {
        val selection = if (includeDeleted) null else "${Transactions.COL_DELETED} = 0"
        val results = mutableListOf<ExpenseTransaction>()
        dbHelper.readableDatabase.query(
            Transactions.TABLE,
            null,
            selection,
            null,
            null,
            null,
            "${Transactions.COL_DATE_TIME} DESC, ${Transactions.COL_CREATED_AT} DESC, ${Transactions.COL_ID} ASC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results += cursor.readTransaction()
            }
        }
        return results
    }

    override fun insertCategoryIfAbsent(category: Category) {
        val values = ContentValues().apply {
            put(Categories.COL_ID, category.id)
            put(Categories.COL_NAME, category.name)
            put(Categories.COL_UPDATED_AT, category.updatedAtMillis)
            put(Categories.COL_DELETED, if (category.deleted) 1 else 0)
        }
        dbHelper.writableDatabase.insertWithOnConflict(
            Categories.TABLE,
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE,
        )
    }

    override fun upsertCategory(category: Category) {
        val values = ContentValues().apply {
            put(Categories.COL_ID, category.id)
            put(Categories.COL_NAME, category.name)
            put(Categories.COL_UPDATED_AT, category.updatedAtMillis)
            put(Categories.COL_DELETED, if (category.deleted) 1 else 0)
        }
        dbHelper.writableDatabase.insertWithOnConflict(
            Categories.TABLE,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    override fun findCategoryById(id: String): Category? {
        dbHelper.readableDatabase.query(
            Categories.TABLE,
            null,
            "${Categories.COL_ID} = ?",
            arrayOf(id),
            null,
            null,
            null,
            "1",
        ).use { cursor ->
            return if (cursor.moveToFirst()) {
                Category(
                    id = cursor.getString(cursor.getColumnIndexOrThrow(Categories.COL_ID)),
                    name = cursor.getString(cursor.getColumnIndexOrThrow(Categories.COL_NAME)),
                    updatedAtMillis = cursor.getLong(cursor.getColumnIndexOrThrow(Categories.COL_UPDATED_AT)),
                    deleted = cursor.getInt(cursor.getColumnIndexOrThrow(Categories.COL_DELETED)) != 0,
                )
            } else {
                null
            }
        }
    }

    override fun getAllCategories(includeDeleted: Boolean): List<Category> {
        val selection = if (includeDeleted) null else "${Categories.COL_DELETED} = 0"
        val results = mutableListOf<Category>()
        dbHelper.readableDatabase.query(
            Categories.TABLE,
            null,
            selection,
            null,
            null,
            null,
            "rowid ASC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results += Category(
                    id = cursor.getString(cursor.getColumnIndexOrThrow(Categories.COL_ID)),
                    name = cursor.getString(cursor.getColumnIndexOrThrow(Categories.COL_NAME)),
                    updatedAtMillis = cursor.getLong(cursor.getColumnIndexOrThrow(Categories.COL_UPDATED_AT)),
                    deleted = cursor.getInt(cursor.getColumnIndexOrThrow(Categories.COL_DELETED)) != 0,
                )
            }
        }
        return results
    }

    override fun replaceAllData(categories: List<Category>, transactions: List<ExpenseTransaction>) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            db.delete(Categories.TABLE, null, null)
            db.delete(Transactions.TABLE, null, null)
            for (category in categories) {
                val values = ContentValues().apply {
                    put(Categories.COL_ID, category.id)
                    put(Categories.COL_NAME, category.name)
                    put(Categories.COL_UPDATED_AT, category.updatedAtMillis)
                    put(Categories.COL_DELETED, if (category.deleted) 1 else 0)
                }
                db.insertWithOnConflict(Categories.TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            for (entry in transactions) {
                val values = ContentValues().apply {
                    put(Transactions.COL_ID, entry.id)
                    put(Transactions.COL_TYPE, entry.type.dbValue)
                    put(Transactions.COL_AMOUNT_PAISE, entry.amountPaise)
                    put(Transactions.COL_ACCOUNT, entry.account.dbValue)
                    if (entry.toAccount != null) put(Transactions.COL_TO_ACCOUNT, entry.toAccount.dbValue) else putNull(Transactions.COL_TO_ACCOUNT)
                    if (entry.categoryId != null) put(Transactions.COL_CATEGORY_ID, entry.categoryId) else putNull(Transactions.COL_CATEGORY_ID)
                    if (entry.note != null) put(Transactions.COL_NOTE, entry.note) else putNull(Transactions.COL_NOTE)
                    put(Transactions.COL_DATE_TIME, entry.dateTimeMillis)
                    put(Transactions.COL_CREATED_AT, entry.createdAtMillis)
                    put(Transactions.COL_UPDATED_AT, entry.updatedAtMillis)
                    put(Transactions.COL_DELETED, if (entry.deleted) 1 else 0)
                    if (entry.receiptPhotoName != null) put(Transactions.COL_RECEIPT_PHOTO_NAME, entry.receiptPhotoName) else putNull(Transactions.COL_RECEIPT_PHOTO_NAME)
                    if (entry.locationName != null) put(Transactions.COL_LOCATION_NAME, entry.locationName) else putNull(Transactions.COL_LOCATION_NAME)
                    if (entry.latitude != null) put(Transactions.COL_LATITUDE, entry.latitude) else putNull(Transactions.COL_LATITUDE)
                    if (entry.longitude != null) put(Transactions.COL_LONGITUDE, entry.longitude) else putNull(Transactions.COL_LONGITUDE)
                    put(Transactions.COL_SPLIT_OWED_PAISE, entry.splitOwedPaise)
                    put(Transactions.COL_SPLIT_SETTLED, if (entry.splitSettled) 1 else 0)
                }
                db.insertWithOnConflict(Transactions.TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun Cursor.readTransaction(): ExpenseTransaction {
        val toAccountIdx = getColumnIndexOrThrow(Transactions.COL_TO_ACCOUNT)
        val categoryIdx = getColumnIndexOrThrow(Transactions.COL_CATEGORY_ID)
        val noteIdx = getColumnIndexOrThrow(Transactions.COL_NOTE)
        val photoIdx = getColumnIndex(Transactions.COL_RECEIPT_PHOTO_NAME)
        val locNameIdx = getColumnIndex(Transactions.COL_LOCATION_NAME)
        val latIdx = getColumnIndex(Transactions.COL_LATITUDE)
        val lngIdx = getColumnIndex(Transactions.COL_LONGITUDE)
        val splitOwedIdx = getColumnIndex(Transactions.COL_SPLIT_OWED_PAISE)
        val splitSettledIdx = getColumnIndex(Transactions.COL_SPLIT_SETTLED)
        return ExpenseTransaction(
            id = getString(getColumnIndexOrThrow(Transactions.COL_ID)),
            type = TransactionType.fromDbValue(getString(getColumnIndexOrThrow(Transactions.COL_TYPE))),
            amountPaise = getLong(getColumnIndexOrThrow(Transactions.COL_AMOUNT_PAISE)),
            account = AccountType.fromDbValue(getString(getColumnIndexOrThrow(Transactions.COL_ACCOUNT))),
            toAccount = if (isNull(toAccountIdx)) null else AccountType.fromDbValue(getString(toAccountIdx)),
            categoryId = if (isNull(categoryIdx)) null else getString(categoryIdx),
            note = if (isNull(noteIdx)) null else getString(noteIdx),
            dateTimeMillis = getLong(getColumnIndexOrThrow(Transactions.COL_DATE_TIME)),
            createdAtMillis = getLong(getColumnIndexOrThrow(Transactions.COL_CREATED_AT)),
            updatedAtMillis = getLong(getColumnIndexOrThrow(Transactions.COL_UPDATED_AT)),
            deleted = getInt(getColumnIndexOrThrow(Transactions.COL_DELETED)) != 0,
            receiptPhotoName = if (photoIdx < 0 || isNull(photoIdx)) null else getString(photoIdx),
            locationName = if (locNameIdx < 0 || isNull(locNameIdx)) null else getString(locNameIdx),
            latitude = if (latIdx < 0 || isNull(latIdx)) null else getDouble(latIdx),
            longitude = if (lngIdx < 0 || isNull(lngIdx)) null else getDouble(lngIdx),
            splitOwedPaise = if (splitOwedIdx < 0 || isNull(splitOwedIdx)) 0L else getLong(splitOwedIdx),
            splitSettled = splitSettledIdx >= 0 && !isNull(splitSettledIdx) && getInt(splitSettledIdx) != 0,
        )
    }
}

/** Provides a single app-scoped SQLite repository instance (wired to screens in Phase 3). */
object ExpenseDatabaseProvider {
    @Volatile
    private var repository: ExpenseRepository? = null

    fun getRepository(context: Context): ExpenseRepository {
        val existing = repository
        if (existing != null) return existing
        return synchronized(this) {
            repository ?: run {
                val helper = ExpenseDatabaseHelper(context.applicationContext)
                ExpenseRepository(SqliteExpenseStorage(helper)).also {
                    it.ensureDefaultCategories()
                    repository = it
                }
            }
        }
    }
}
