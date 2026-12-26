package com.jenil.expensetracker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.jenil.expensetracker.MainActivity
import com.jenil.expensetracker.R
import com.jenil.expensetracker.data.ExpenseDatabaseProvider
import com.jenil.expensetracker.data.SharedPreferencesUserPreferences
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.TransactionType
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executors

/** Home-screen widget showing today's spending and 1-tap `+ UPI` / `+ Cash` entry buttons. */
class ExpenseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        executor.execute {
            try {
                updateWidgetIds(appContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_ADD_UPI = "com.jenil.expensetracker.widget.ACTION_ADD_UPI"
        const val ACTION_ADD_CASH = "com.jenil.expensetracker.widget.ACTION_ADD_CASH"
        const val EXTRA_QUICK_ACTION = "extra_quick_action"
        const val QUICK_ACTION_ADD_UPI = "add_upi"
        const val QUICK_ACTION_ADD_CASH = "add_cash"

        private val executor = Executors.newSingleThreadExecutor()

        fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val component = ComponentName(appContext, ExpenseWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            executor.execute {
                runCatching { updateWidgetIds(appContext, manager, ids) }
            }
        }

        private fun updateWidgetIds(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val prefs = SharedPreferencesUserPreferences(context)
            val hidden = prefs.isBalancesHidden()
            val setupDone = prefs.isSetupCompleted()

            var spentTodayText = "₹0.00"
            var totalText = "Total ₹0.00"
            if (setupDone) {
                val repo = ExpenseDatabaseProvider.getRepository(context)
                val transactions = repo.listTransactions(includeDeleted = false)
                val balances = MoneyRules.calculateBalanceSummary(transactions)
                val zone = ZoneId.systemDefault()
                val todayRange = MoneyRules.dayRange(LocalDate.now(zone), zone)
                val spentToday = MoneyRules.filterByRange(transactions, todayRange)
                    .filter { it.type == TransactionType.DEBIT }
                    .sumOf { it.personalSharePaise() }
                spentTodayText = if (hidden) "₹••••" else MoneyRules.formatInr(spentToday)
                totalText = if (hidden) "Total ₹••••" else "Total ${MoneyRules.formatInr(balances.totalBalancePaise)}"
            } else {
                spentTodayText = "Tap to set up"
                totalText = ""
            }

            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val openHomeIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val openHomePending = PendingIntent.getActivity(context, 100, openHomeIntent, flags)

            val upiIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_ADD_UPI
                putExtra(EXTRA_QUICK_ACTION, QUICK_ACTION_ADD_UPI)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val upiPending = PendingIntent.getActivity(context, 101, upiIntent, flags)

            val cashIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_ADD_CASH
                putExtra(EXTRA_QUICK_ACTION, QUICK_ACTION_ADD_CASH)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val cashPending = PendingIntent.getActivity(context, 102, cashIntent, flags)

            for (appWidgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_expense_tracker).apply {
                    setTextViewText(R.id.widget_spent_text, spentTodayText)
                    setTextViewText(R.id.widget_total_text, totalText)
                    setOnClickPendingIntent(R.id.widget_root, openHomePending)
                    setOnClickPendingIntent(R.id.widget_btn_upi, upiPending)
                    setOnClickPendingIntent(R.id.widget_btn_cash, cashPending)
                }
                manager.updateAppWidget(appWidgetId, views)
            }
        }
    }
}
