package com.jenil.expensetracker

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.jenil.expensetracker.features.AppShell
import com.jenil.expensetracker.ui.theme.ExpenseTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Ensure system window never applies full-screen blur behind dialogs.
        window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        setContent {
            ExpenseTheme {
                AppShell()
            }
        }
    }
}
