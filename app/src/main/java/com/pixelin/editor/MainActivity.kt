package com.pixelin.editor

import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.pixelin.editor.ui.compose.screen.EditorScreen
import com.pixelin.editor.ui.vm.EditorViewModel
import java.io.File

/** Single activity that hosts the editor screen and owns insets, back and crash handling. */
class MainActivity : ComponentActivity() {

    private val viewModel: EditorViewModel by viewModels {
        EditorViewModel.Factory(application)
    }

    private var backArmedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashLogger()
        com.pixelin.editor.ui.file.FileLaunchers.attach(this, viewModel)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        installBackHandling()
        setContent {
            val uiState by viewModel.state.collectAsState()
            LaunchedEffect(uiState.settings.immersiveMode) {
                if (uiState.settings.immersiveMode) {
                    insetsController.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    insetsController.hide(WindowInsetsCompat.Type.statusBars())
                } else {
                    insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                    insetsController.show(WindowInsetsCompat.Type.statusBars())
                }
            }
            com.pixelin.editor.ui.theme.ProvideUiTheme(uiState.settings.themeMode) {
                EditorScreen(viewModel)
            }
        }
    }

    /** Two-step back exit: the first press only hints, a repeat within EXIT_WINDOW_MS finishes. */
    private fun installBackHandling() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    val now = SystemClock.elapsedRealtime()
                    if (now - backArmedAt <= EXIT_WINDOW_MS) {
                        finish()
                        return
                    }
                    backArmedAt = now
                    viewModel.showTransientHint(R.string.msg_press_back_again)
                }
            },
        )
    }

    override fun onStop() {
        super.onStop()
        viewModel.saveOnExit()
    }

    /** Writes the last uncaught exception to last_crash.txt, then hands off to the previous handler. */
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val text = buildString {
                    appendLine("time=${System.currentTimeMillis()}")
                    appendLine("thread=${thread.name}")
                    appendLine(Log.getStackTraceString(error))
                }
                File(filesDir, "last_crash.txt").writeText(text)
                Log.e("PixelCrash", text)
            }
            previous?.uncaughtException(thread, error)
        }
    }

    private companion object {
        const val EXIT_WINDOW_MS = 2000L
    }
}




