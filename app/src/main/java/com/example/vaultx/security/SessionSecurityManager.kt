package com.example.vaultx.security

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class VaultLockState {
    UNINITIALIZED,
    LOCKED,
    UNLOCKED,
}

class SessionSecurityManager(
    private val context: Context,
    private val onLockTriggered: () -> Unit,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : DefaultLifecycleObserver {

    private val _lockState = MutableStateFlow(VaultLockState.UNINITIALIZED)
    val lockState: StateFlow<VaultLockState> = _lockState.asStateFlow()

    @Volatile
    private var autoLockTimeoutSeconds: Int = 120

    @Volatile
    private var lockOnScreenOff: Boolean = true

    @Volatile
    private var lastActivityMs: Long = System.currentTimeMillis()

    @Volatile
    private var backgroundedAtMs: Long? = null

    private var inactivityJob: Job? = null
    private var screenOffReceiverRegistered = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF && lockOnScreenOff) {
                lockNow()
            }
        }
    }

    fun startMonitoring() {
        runCatching {
            ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        }
        if (!screenOffReceiverRegistered) {
            runCatching {
                context.applicationContext.registerReceiver(
                    screenOffReceiver,
                    IntentFilter(Intent.ACTION_SCREEN_OFF),
                )
                screenOffReceiverRegistered = true
            }
        }
    }

    fun stopMonitoring() {
        runCatching {
            ProcessLifecycleOwner.get().lifecycle.removeObserver(this)
        }
        if (screenOffReceiverRegistered) {
            runCatching {
                context.applicationContext.unregisterReceiver(screenOffReceiver)
            }
            screenOffReceiverRegistered = false
        }
        inactivityJob?.cancel()
    }

    fun updatePolicy(timeoutSeconds: Int, lockScreenOff: Boolean) {
        autoLockTimeoutSeconds = timeoutSeconds
        lockOnScreenOff = lockScreenOff
        if (_lockState.value == VaultLockState.UNLOCKED) {
            restartInactivityWatcher()
        }
    }

    fun setInitialized(hasVault: Boolean) {
        if (!hasVault) {
            _lockState.value = VaultLockState.UNINITIALIZED
        } else if (_lockState.value == VaultLockState.UNINITIALIZED) {
            _lockState.value = VaultLockState.LOCKED
        }
    }

    fun markUnlocked() {
        lastActivityMs = System.currentTimeMillis()
        backgroundedAtMs = null
        _lockState.value = VaultLockState.UNLOCKED
        restartInactivityWatcher()
    }

    fun recordUserActivity() {
        if (_lockState.value == VaultLockState.UNLOCKED) {
            lastActivityMs = System.currentTimeMillis()
        }
    }

    fun lockNow() {
        inactivityJob?.cancel()
        inactivityJob = null
        if (_lockState.value == VaultLockState.UNLOCKED) {
            _lockState.value = VaultLockState.LOCKED
            onLockTriggered()
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        if (_lockState.value != VaultLockState.UNLOCKED) return
        if (autoLockTimeoutSeconds <= 0) {
            lockNow()
        } else {
            backgroundedAtMs = System.currentTimeMillis()
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        if (_lockState.value != VaultLockState.UNLOCKED) return
        val bgAt = backgroundedAtMs
        backgroundedAtMs = null
        if (bgAt != null && autoLockTimeoutSeconds > 0) {
            val elapsedSec = (System.currentTimeMillis() - bgAt) / 1000L
            if (elapsedSec >= autoLockTimeoutSeconds) {
                lockNow()
                return
            }
        }
        recordUserActivity()
        restartInactivityWatcher()
    }

    private fun restartInactivityWatcher() {
        inactivityJob?.cancel()
        val timeout = autoLockTimeoutSeconds
        if (timeout <= 0) return

        inactivityJob = scope.launch {
            while (_lockState.value == VaultLockState.UNLOCKED) {
                delay(2000L)
                val idleSeconds = (System.currentTimeMillis() - lastActivityMs) / 1000L
                if (idleSeconds >= timeout) {
                    lockNow()
                    break
                }
            }
        }
    }
}
