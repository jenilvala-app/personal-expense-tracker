package com.jenil.expensetracker.data

/**
 * SQLite schema constants matching Section 5 of the build plan.
 * Pure Kotlin (no Android imports) so schema SQL can be verified in JVM tests and host sqlite3.
 */
object DatabaseContract {
    const val DATABASE_NAME = "expense_tracker.db"
    const val DATABASE_VERSION = 3

    object Transactions {
        const val TABLE = "transactions"
        const val COL_ID = "id"
        const val COL_TYPE = "type"
        const val COL_AMOUNT_PAISE = "amount_paise"
        const val COL_ACCOUNT = "account"
        const val COL_TO_ACCOUNT = "to_account"
        const val COL_CATEGORY_ID = "category_id"
        const val COL_NOTE = "note"
        const val COL_DATE_TIME = "date_time"
        const val COL_CREATED_AT = "created_at"
        const val COL_UPDATED_AT = "updated_at"
        const val COL_DELETED = "deleted"
        const val COL_RECEIPT_PHOTO_NAME = "receipt_photo_name"
        const val COL_LOCATION_NAME = "location_name"
        const val COL_LATITUDE = "latitude"
        const val COL_LONGITUDE = "longitude"

        const val CREATE_SQL = """
            CREATE TABLE IF NOT EXISTS $TABLE (
                $COL_ID TEXT PRIMARY KEY NOT NULL,
                $COL_TYPE TEXT NOT NULL CHECK ($COL_TYPE IN ('credit', 'debit', 'transfer', 'opening')),
                $COL_AMOUNT_PAISE INTEGER NOT NULL CHECK ($COL_AMOUNT_PAISE >= 0),
                $COL_ACCOUNT TEXT NOT NULL CHECK ($COL_ACCOUNT IN ('upi', 'cash')),
                $COL_TO_ACCOUNT TEXT CHECK ($COL_TO_ACCOUNT IS NULL OR $COL_TO_ACCOUNT IN ('upi', 'cash')),
                $COL_CATEGORY_ID TEXT,
                $COL_NOTE TEXT,
                $COL_DATE_TIME INTEGER NOT NULL,
                $COL_CREATED_AT INTEGER NOT NULL,
                $COL_UPDATED_AT INTEGER NOT NULL,
                $COL_DELETED INTEGER NOT NULL DEFAULT 0 CHECK ($COL_DELETED IN (0, 1)),
                $COL_RECEIPT_PHOTO_NAME TEXT,
                $COL_LOCATION_NAME TEXT,
                $COL_LATITUDE REAL,
                $COL_LONGITUDE REAL
            )
        """

        const val MIGRATE_V1_TO_V2_PHOTO_SQL = "ALTER TABLE $TABLE ADD COLUMN $COL_RECEIPT_PHOTO_NAME TEXT"
        const val MIGRATE_V1_TO_V2_LOCATION_SQL = "ALTER TABLE $TABLE ADD COLUMN $COL_LOCATION_NAME TEXT"
        const val MIGRATE_V1_TO_V2_LAT_SQL = "ALTER TABLE $TABLE ADD COLUMN $COL_LATITUDE REAL"
        const val MIGRATE_V1_TO_V2_LNG_SQL = "ALTER TABLE $TABLE ADD COLUMN $COL_LONGITUDE REAL"

        const val CREATE_INDEX_DATE_SQL =
            "CREATE INDEX IF NOT EXISTS idx_transactions_date_time ON $TABLE ($COL_DATE_TIME DESC)"
        const val CREATE_INDEX_DELETED_SQL =
            "CREATE INDEX IF NOT EXISTS idx_transactions_deleted ON $TABLE ($COL_DELETED)"
        const val CREATE_INDEX_ACCOUNT_SQL =
            "CREATE INDEX IF NOT EXISTS idx_transactions_account ON $TABLE ($COL_ACCOUNT)"
    }

    object Categories {
        const val TABLE = "categories"
        const val COL_ID = "id"
        const val COL_NAME = "name"
        const val COL_UPDATED_AT = "updated_at"
        const val COL_DELETED = "deleted"

        const val CREATE_SQL = """
            CREATE TABLE IF NOT EXISTS $TABLE (
                $COL_ID TEXT PRIMARY KEY NOT NULL,
                $COL_NAME TEXT NOT NULL,
                $COL_UPDATED_AT INTEGER NOT NULL,
                $COL_DELETED INTEGER NOT NULL DEFAULT 0 CHECK ($COL_DELETED IN (0, 1))
            )
        """
    }

    object RecurringBills {
        const val TABLE = "recurring_bills"
        const val COL_ID = "id"
        const val COL_NAME = "name"
        const val COL_AMOUNT_PAISE = "amount_paise"
        const val COL_ACCOUNT = "account"
        const val COL_CATEGORY_ID = "category_id"
        const val COL_REPEAT_MONTHS = "repeat_months"
        const val COL_NEXT_DUE_EPOCH_DAY = "next_due_epoch_day"
        const val COL_NOTE = "note"
        const val COL_UPDATED_AT = "updated_at"
        const val COL_DELETED = "deleted"

        const val CREATE_SQL = """
            CREATE TABLE IF NOT EXISTS $TABLE (
                $COL_ID TEXT PRIMARY KEY NOT NULL,
                $COL_NAME TEXT NOT NULL,
                $COL_AMOUNT_PAISE INTEGER NOT NULL CHECK ($COL_AMOUNT_PAISE >= 0),
                $COL_ACCOUNT TEXT NOT NULL CHECK ($COL_ACCOUNT IN ('upi', 'cash')),
                $COL_CATEGORY_ID TEXT NOT NULL,
                $COL_REPEAT_MONTHS INTEGER NOT NULL CHECK ($COL_REPEAT_MONTHS >= 1),
                $COL_NEXT_DUE_EPOCH_DAY INTEGER NOT NULL,
                $COL_NOTE TEXT,
                $COL_UPDATED_AT INTEGER NOT NULL,
                $COL_DELETED INTEGER NOT NULL DEFAULT 0 CHECK ($COL_DELETED IN (0, 1))
            )
        """
    }
}
