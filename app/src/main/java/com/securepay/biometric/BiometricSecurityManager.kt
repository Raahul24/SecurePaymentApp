package com.securepay.biometric

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import com.securepay.security.SecurityConstants
import java.security.*
import java.security.spec.ECGenParameterSpec
import javax.crypto.Cipher

/**
 * Manages hardware-backed biometric authentication and cryptographic operations.
 * This class handles:
 * - Android Keystore key generation
 * - Biometric-bound key access
 * - Transaction signing with hardware-backed keys
 */
class BiometricSecurityManager(private val context: Context) {

    private val keyStore: KeyStore = KeyStore.getInstance(SecurityConstants.KEYSTORE_PROVIDER).apply {
        load(null)
    }

    companion object {
        private const val TAG = "BiometricSecurityMgr"
        private const val EC_CURVE = "secp256r1" // NIST P-256
    }

    /**
     * Check if biometric hardware is available and enrolled.
     */
    fun isBiometricAvailable(): BiometricStatus {
        val biometricManager = BiometricManager.from(context)
        return when (biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricStatus.NO_HARDWARE
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricStatus.HARDWARE_UNAVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NOT_ENROLLED
            BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> BiometricStatus.SECURITY_UPDATE_REQUIRED
            else -> BiometricStatus.UNKNOWN_ERROR
        }
    }

    /**
     * Generate a hardware-backed EC key pair bound to biometric authentication.
     * This key can ONLY be used after successful fingerprint authentication.
     */
    fun generateBiometricBoundKey(): Boolean {
        return try {
            // Delete existing key if present
            if (keyStore.containsAlias(SecurityConstants.PAYMENT_KEY_ALIAS)) {
                keyStore.deleteEntry(SecurityConstants.PAYMENT_KEY_ALIAS)
                Log.d(TAG, "Deleted existing key")
            }

            val keyPairGenerator = KeyPairGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_EC,
                SecurityConstants.KEYSTORE_PROVIDER
            )

            val parameterSpec = KeyGenParameterSpec.Builder(
                SecurityConstants.PAYMENT_KEY_ALIAS,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            ).apply {
                setAlgorithmParameterSpec(ECGenParameterSpec(EC_CURVE))
                setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
                
                // CRITICAL: Require user authentication for every key use
                setUserAuthenticationRequired(true)
                
                // Require strong biometric (fingerprint, not face on some devices)
                setUserAuthenticationParameters(
                    0, // 0 = require auth for every use
                    KeyProperties.AUTH_BIOMETRIC_STRONG
                )
                
                // Invalidate key if biometric enrollment changes
                setInvalidatedByBiometricEnrollment(true)
            }.build()

            keyPairGenerator.initialize(parameterSpec)
            val keyPair = keyPairGenerator.generateKeyPair()
            
            Log.d(TAG, "Generated biometric-bound key pair")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate key", e)
            false
        }
    }

    /**
     * Get the public key for backend registration.
     * Returns Base64-encoded public key in X.509 format.
     */
    fun getPublicKey(): String? {
        return try {
            val entry = keyStore.getEntry(SecurityConstants.PAYMENT_KEY_ALIAS, null) as? KeyStore.PrivateKeyEntry
            val publicKey = entry?.certificate?.publicKey
            publicKey?.let {
                Base64.encodeToString(it.encoded, Base64.NO_WRAP)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get public key", e)
            null
        }
    }

    /**
     * Check if enrollment key exists.
     */
    fun isEnrolled(): Boolean {
        return keyStore.containsAlias(SecurityConstants.PAYMENT_KEY_ALIAS)
    }

    /**
     * Create a Signature object for transaction signing.
     * This signature object will be used with BiometricPrompt.
     */
    fun createSignature(): Signature? {
        return try {
            val entry = keyStore.getEntry(SecurityConstants.PAYMENT_KEY_ALIAS, null) as? KeyStore.PrivateKeyEntry
            val privateKey = entry?.privateKey ?: return null

            Signature.getInstance(SecurityConstants.SIGNATURE_ALGORITHM).apply {
                initSign(privateKey)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create signature", e)
            null
        }
    }

    /**
     * Sign transaction data after biometric authentication.
     * This is called AFTER BiometricPrompt succeeds.
     */
    fun signTransaction(signature: Signature, transactionData: ByteArray): String? {
        return try {
            signature.update(transactionData)
            val signatureBytes = signature.sign()
            Base64.encodeToString(signatureBytes, Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sign transaction", e)
            null
        }
    }

    /**
     * Create BiometricPrompt with transaction context.
     */
    fun createBiometricPrompt(
        activity: FragmentActivity,
        onSuccess: (BiometricPrompt.AuthenticationResult) -> Unit,
        onError: (Int, String) -> Unit
    ): BiometricPrompt {
        val executor = context.mainExecutor

        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                Log.d(TAG, "Biometric authentication succeeded")
                onSuccess(result)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                Log.e(TAG, "Biometric authentication error: $errorCode - $errString")
                onError(errorCode, errString.toString())
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                Log.w(TAG, "Biometric authentication failed - fingerprint not recognized")
            }
        }

        return BiometricPrompt(activity, executor, callback)
    }

    /**
     * Create BiometricPrompt.PromptInfo for payment authorization.
     */
    fun createPromptInfo(amount: String, merchantId: String): BiometricPrompt.PromptInfo {
        return BiometricPrompt.PromptInfo.Builder()
            .setTitle("Authorize Payment")
            .setSubtitle("Amount: $amount")
            .setDescription("Merchant: $merchantId\nAuthenticate to complete payment")
            .setNegativeButtonText("Cancel")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setConfirmationRequired(true) // Require explicit confirmation
            .build()
    }

    enum class BiometricStatus {
        AVAILABLE,
        NO_HARDWARE,
        HARDWARE_UNAVAILABLE,
        NOT_ENROLLED,
        SECURITY_UPDATE_REQUIRED,
        UNKNOWN_ERROR
    }
}
