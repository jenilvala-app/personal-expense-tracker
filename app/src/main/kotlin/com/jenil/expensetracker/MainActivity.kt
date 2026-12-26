package com.jenil.expensetracker

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import com.jenil.expensetracker.features.AppShell
import com.jenil.expensetracker.ui.theme.ExpenseTheme
import com.jenil.expensetracker.widget.ExpenseWidgetProvider

class MainActivity : FragmentActivity() {
    private var pendingQuickAction by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Ensure system window never applies full-screen blur behind dialogs.
        window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        pendingQuickAction = extractQuickAction(intent)
        setContent {
            ExpenseTheme {
                AppShell(
                    quickLaunchAction = pendingQuickAction,
                    onConsumeQuickLaunchAction = { pendingQuickAction = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val quick = extractQuickAction(intent)
        if (quick != null) {
            pendingQuickAction = quick
        }
    }

    private fun extractQuickAction(intent: Intent?): String? {
        if (intent == null) return null
        return intent.getStringExtra(ExpenseWidgetProvider.EXTRA_QUICK_ACTION) ?: when (intent.action) {
            ExpenseWidgetProvider.ACTION_ADD_UPI -> ExpenseWidgetProvider.QUICK_ACTION_ADD_UPI
            ExpenseWidgetProvider.ACTION_ADD_CASH -> ExpenseWidgetProvider.QUICK_ACTION_ADD_CASH
            else -> null
        }
    }
}
