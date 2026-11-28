package com.example

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.VaultXTheme
import com.example.vaultx.ui.navigation.VaultXNavHost
import com.example.vaultx.ui.viewmodel.VaultViewModel

class MainActivity : FragmentActivity() {

    private val viewModel: VaultViewModel by viewModels {
        VaultViewModel.factory(application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val windowPrefs = getSharedPreferences("vaultx_window_prefs", Context.MODE_PRIVATE)
        val initialFlagSecure = windowPrefs.getBoolean("flag_secure_enabled", true)
        if (initialFlagSecure) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            var lastAppliedFlagSecure by remember { mutableStateOf<Boolean?>(null) }

            LaunchedEffect(uiState.settings.flagSecureEnabled) {
                val enabled = uiState.settings.flagSecureEnabled
                windowPrefs.edit().putBoolean("flag_secure_enabled", enabled).apply()

                if (enabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }

                if (window.decorView.isAttachedToWindow) {
                    runCatching {
                        windowManager.updateViewLayout(window.decorView, window.attributes)
                    }
                }

                val wasEnabled = lastAppliedFlagSecure
                lastAppliedFlagSecure = enabled

                val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
                if (wasEnabled == true && !enabled && !isRobolectric) {
                    window.decorView.post {
                        if (!isFinishing && !isDestroyed) {
                            recreate()
                        }
                    }
                }
            }

            VaultXTheme(
                themeMode = uiState.settings.themeMode,
                dynamicColor = uiState.settings.dynamicColorEnabled,
            ) {
                VaultXNavHost(
                    viewModel = viewModel,
                    uiState = uiState,
                )
            }
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (ev?.action == MotionEvent.ACTION_DOWN) {
            viewModel.recordActivity()
        }
        return super.dispatchTouchEvent(ev)
    }
}
