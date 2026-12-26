package com.jenil.expensetracker.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.jenil.expensetracker.domain.DefaultCategories

/** Android SQLite helper managing `transactions` and `categories` tables and default seeds. */
class ExpenseDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context,
    DatabaseContract.DATABASE_NAME,
    null,
    DatabaseContract.DATABASE_VERSION,
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(DatabaseContract.Categories.CREATE_SQL)
        db.execSQL(DatabaseContract.Transactions.CREATE_SQL)
        db.execSQL(DatabaseContract.Transactions.CREATE_INDEX_DATE_SQL)
        db.execSQL(DatabaseContract.Transactions.CREATE_INDEX_DELETED_SQL)
        db.execSQL(DatabaseContract.Transactions.CREATE_INDEX_ACCOUNT_SQL)
        seedDefaultCategories(db, System.currentTimeMillis())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(DatabaseContract.Transactions.MIGRATE_V1_TO_V2_PHOTO_SQL)
            db.execSQL(DatabaseContract.Transactions.MIGRATE_V1_TO_V2_LOCATION_SQL)
            db.execSQL(DatabaseContract.Transactions.MIGRATE_V1_TO_V2_LAT_SQL)
            db.execSQL(DatabaseContract.Transactions.MIGRATE_V1_TO_V2_LNG_SQL)
        }
        // Clean up unused recurring_bills table for users upgrading from v1.2.0.
        if (oldVersion == 3 && newVersion > 3) {
            db.execSQL("DROP TABLE IF EXISTS recurring_bills")
        }
        if (oldVersion < 5) {
            db.execSQL(DatabaseContract.Transactions.MIGRATE_V4_TO_V5_SPLIT_OWED_SQL)
            db.execSQL(DatabaseContract.Transactions.MIGRATE_V4_TO_V5_SPLIT_SETTLED_SQL)
        }
    }

    internal fun seedDefaultCategories(db: SQLiteDatabase, timestampMillis: Long) {
        db.beginTransaction()
        try {
            for (category in DefaultCategories.seed(timestampMillis)) {
                val values = ContentValues().apply {
                    put(DatabaseContract.Categories.COL_ID, category.id)
                    put(DatabaseContract.Categories.COL_NAME, category.name)
                    put(DatabaseContract.Categories.COL_UPDATED_AT, category.updatedAtMillis)
                    put(DatabaseContract.Categories.COL_DELETED, 0)
                }
                db.insertWithOnConflict(
                    DatabaseContract.Categories.TABLE,
                    null,
                    values,
                    SQLiteDatabase.CONFLICT_IGNORE,
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
