package com.example.core.security

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle

sealed interface BiometricCapability {
    data object Ready : BiometricCapability
    data object NotEnrolled : BiometricCapability
    data class Unavailable(val reason: String) : BiometricCapability
}

object BiometricAuthManager {

    private fun allowedAuthenticators(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
    }

    fun checkCapability(context: Context): BiometricCapability {
        val manager = BiometricManager.from(context)
        return when (manager.canAuthenticate(allowedAuthenticators())) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricCapability.Ready
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricCapability.NotEnrolled
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
                BiometricCapability.Unavailable("Perangkat tidak memiliki sensor biometrik")
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
                BiometricCapability.Unavailable("Sensor biometrik sedang tidak tersedia")
            BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED ->
                BiometricCapability.Unavailable("Pembaruan keamanan sistem diperlukan untuk biometrik")
            else -> BiometricCapability.Unavailable("Autentikasi biometrik tidak didukung di perangkat ini")
        }
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed ||
            !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        ) {
            onError("Jendela aplikasi belum siap untuk dialog biometrik. Ketuk tombol lagi.")
            return
        }

        val capability = checkCapability(activity)
        if (capability !is BiometricCapability.Ready) {
            val message = when (capability) {
                BiometricCapability.NotEnrolled ->
                    "Sidik jari, wajah, atau PIN layar belum diatur di Pengaturan Keamanan Android."
                is BiometricCapability.Unavailable -> capability.reason
                BiometricCapability.Ready -> ""
            }
            onError(message)
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON
                ) {
                    onError("Verifikasi biometrik dibatalkan.")
                } else {
                    onError(errString.toString())
                }
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                onError("Biometrik tidak cocok. Silakan coba lagi.")
            }
        }

        runCatching {
            val prompt = BiometricPrompt(activity, executor, callback)
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(allowedAuthenticators())
                .setConfirmationRequired(false)
                .build()

            prompt.authenticate(promptInfo)
        }.onFailure { err ->
            onError(err.localizedMessage ?: "Gagal membuka dialog biometrik sistem")
        }
    }
}
