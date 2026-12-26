package com.jenil.expensetracker.domain

import java.util.Locale

/** Quick 1-tap repeat entry derived from frequent recent transactions. */
data class QuickRepeatSuggestion(
    val amountPaise: Long,
    val account: AccountType,
    val categoryId: String?,
    val note: String?,
    val label: String,
)

/** Previously visited shop/location tuple carrying optional GPS coordinates. */
data class LocationSuggestion(
    val locationName: String,
    val latitude: Double?,
    val longitude: Double?,
)

/**
 * Pure Kotlin suggestion engine for fast repeat entry chips, note autocomplete,
 * and shop location autocomplete (JVM-testable).
 */
object EntrySuggestions {
    fun quickRepeats(
        transactions: Iterable<ExpenseTransaction>,
        type: TransactionType,
        categories: List<Category>,
        limit: Int = 5,
    ): List<QuickRepeatSuggestion> {
        if (type != TransactionType.DEBIT && type != TransactionType.CREDIT) return emptyList()
        val categoryNames = categories.filter { !it.deleted }.associate { it.id to it.name }

        data class BucketKey(
            val amountPaise: Long,
            val categoryId: String?,
            val normalizedNote: String,
            val account: AccountType,
        )

        data class Accumulator(
            val key: BucketKey,
            val displayNote: String?,
            var count: Int = 0,
            var latestAt: Long = 0L,
        )

        val buckets = linkedMapOf<BucketKey, Accumulator>()
        for (tx in transactions) {
            if (tx.deleted || tx.type != type || tx.amountPaise <= 0L) continue
            val cleanNote = tx.note?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanNote == null && tx.categoryId == null) continue
            val key = BucketKey(
                amountPaise = tx.amountPaise,
                categoryId = tx.categoryId,
                normalizedNote = cleanNote?.lowercase(Locale.ENGLISH).orEmpty(),
                account = tx.account,
            )
            val acc = buckets.getOrPut(key) { Accumulator(key, cleanNote) }
            acc.count += 1
            if (tx.dateTimeMillis > acc.latestAt) {
                acc.latestAt = tx.dateTimeMillis
            }
        }

        return buckets.values
            .sortedWith(
                compareByDescending<Accumulator> { it.count >= 2 }
                    .thenByDescending { it.count }
                    .thenByDescending { it.latestAt },
            )
            .take(limit)
            .map { acc ->
                val amountText = formatCompactRupees(acc.key.amountPaise)
                val desc = acc.displayNote
                    ?: acc.key.categoryId?.let { categoryNames[it] }
                    ?: if (acc.key.account == AccountType.UPI) "UPI" else "Cash"
                QuickRepeatSuggestion(
                    amountPaise = acc.key.amountPaise,
                    account = acc.key.account,
                    categoryId = acc.key.categoryId,
                    note = acc.displayNote,
                    label = "$amountText · ${desc.take(18)}",
                )
            }
    }

    fun noteSuggestions(
        transactions: Iterable<ExpenseTransaction>,
        query: String,
        limit: Int = 5,
    ): List<String> {
        val needle = query.trim().lowercase(Locale.ENGLISH)
        val counts = linkedMapOf<String, Pair<String, Long>>() // lower -> (display, score)
        for (tx in transactions) {
            if (tx.deleted) continue
            val note = tx.note?.trim()?.takeIf { it.length >= 2 } ?: continue
            val lower = note.lowercase(Locale.ENGLISH)
            if (needle.isNotEmpty() && (!lower.contains(needle) || lower == needle)) continue
            val prev = counts[lower]
            val nextScore = (prev?.second ?: 0L) + 1L
            counts[lower] = (prev?.first ?: note) to nextScore
        }
        return counts.values
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    fun locationSuggestions(
        transactions: Iterable<ExpenseTransaction>,
        query: String,
        limit: Int = 4,
    ): List<LocationSuggestion> {
        val needle = query.trim().lowercase(Locale.ENGLISH)
        val best = linkedMapOf<String, Pair<LocationSuggestion, Long>>()
        for (tx in transactions) {
            if (tx.deleted) continue
            val name = tx.locationName?.trim()?.takeIf { it.length >= 2 } ?: continue
            val lower = name.lowercase(Locale.ENGLISH)
            if (needle.isNotEmpty() && (!lower.contains(needle) || lower == needle)) continue
            val existing = best[lower]
            val score = (existing?.second ?: 0L) + 1L
            val currentItem = LocationSuggestion(
                locationName = existing?.first?.locationName ?: name,
                latitude = existing?.first?.latitude ?: tx.latitude,
                longitude = existing?.first?.longitude ?: tx.longitude,
            )
            best[lower] = currentItem to score
        }
        return best.values
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    fun formatCompactRupees(paise: Long): String {
        val rupees = paise / 100L
        val rem = paise % 100L
        return if (rem == 0L) "₹$rupees" else "₹$rupees.${rem.toString().padStart(2, '0')}"
    }
}
