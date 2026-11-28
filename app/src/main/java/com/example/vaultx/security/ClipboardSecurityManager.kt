package com.example.vaultx.security

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ClipboardStatus(
    val isActive: Boolean = false,
    val label: String = "",
    val remainingSeconds: Int = 0,
    val autoClearEnabled: Boolean = true,
)

class ClipboardSecurityManager(
    context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) {
    private val clipboardManager =
        context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    private val _status = MutableStateFlow(ClipboardStatus())
    val status: StateFlow<ClipboardStatus> = _status.asStateFlow()

    private var clearJob: Job? = null

    /**
     * Copies [secretValue] only upon explicit user action, marks it sensitive on Android 13+,
     * and clears the clipboard after [autoClearSeconds] (if > 0).
     */
    fun copySensitive(
        label: String,
        secretValue: String,
        autoClearSeconds: Int,
        isSecret: Boolean = true,
    ) {
        if (secretValue.isEmpty()) return

        val clip = ClipData.newPlainText("VAULTX $label", secretValue)
        if (isSecret && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        clipboardManager.setPrimaryClip(clip)

        clearJob?.cancel()
        if (autoClearSeconds <= 0) {
            _status.value = ClipboardStatus(
                isActive = true,
                label = label,
                remainingSeconds = 0,
                autoClearEnabled = false,
            )
            return
        }

        _status.value = ClipboardStatus(
            isActive = true,
            label = label,
            remainingSeconds = autoClearSeconds,
            autoClearEnabled = true,
        )

        clearJob = scope.launch {
            var remaining = autoClearSeconds
            while (remaining > 0) {
                delay(1000L)
                remaining--
                _status.value = _status.value.copy(remainingSeconds = remaining)
            }
            clearClipboardNow()
        }
    }

    fun clearClipboardNow() {
        clearJob?.cancel()
        clearJob = null
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                clipboardManager.clearPrimaryClip()
            } else {
                clipboardManager.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        } catch (_: Exception) {
            // Fallback on OEMs where background clear might throw SecurityException
            runCatching { clipboardManager.setPrimaryClip(ClipData.newPlainText("", "")) }
        }
        _status.value = ClipboardStatus(isActive = false)
    }
}
