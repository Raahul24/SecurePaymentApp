package com.securepay.ui

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricPrompt
import androidx.lifecycle.lifecycleScope
import com.securepay.biometric.BiometricSecurityManager
import com.securepay.databinding.ActivityPaymentBinding
import com.securepay.network.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.Signature

/**
 * Payment activity for authorizing transactions with fingerprint liveness detection.
 */
class PaymentActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPaymentBinding
    private lateinit var securityManager: BiometricSecurityManager
    private lateinit var apiService: PaymentApiService
    
    private var userId: String = ""
    private var currentNonce: String = ""
    private var currentTransactionId: String = ""
    private var currentAmount: String = ""
    private var currentMerchant: String = ""

    companion object {
        private const val TAG = "PaymentActivity"
        const val EXTRA_AMOUNT = "amount"
        const val EXTRA_MERCHANT = "merchant"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPaymentBinding.inflate(layoutInflater)
        setContentView(binding.root)

        securityManager = BiometricSecurityManager(this)
        apiService = PaymentApiService.create()

        // Get user ID
        userId = getSharedPreferences("SecurePayPrefs", MODE_PRIVATE)
            .getString("user_id", "") ?: ""

        if (userId.isEmpty()) {
            Toast.makeText(this, "Not enrolled. Please enroll first.", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        // Get transaction details from intent
        currentAmount = intent.getStringExtra(EXTRA_AMOUNT) ?: "0.00"
        currentMerchant = intent.getStringExtra(EXTRA_MERCHANT) ?: "Unknown Merchant"

        setupUI()
    }

    private fun setupUI() {
        binding.tvAmount.text = "$$currentAmount"
        binding.tvMerchant.text = currentMerchant

        binding.btnAuthorize.setOnClickListener {
            initiatePayment()
        }

        binding.btnCancel.setOnClickListener {
            finish()
        }
    }

    private fun initiatePayment() {
        binding.btnAuthorize.isEnabled = false
        binding.progressBar.visibility = android.view.View.VISIBLE
        binding.tvStatus.text = "Requesting transaction nonce..."

        lifecycleScope.launch {
            try {
                // Step 1: Get nonce from backend
                val nonceRequest = NonceRequest(userId, currentAmount, currentMerchant)
                val nonceResponse = withContext(Dispatchers.IO) {
                    apiService.getNonce(nonceRequest)
                }

                if (!nonceResponse.isSuccessful || nonceResponse.body()?.success != true) {
                    showError("Failed to get transaction nonce: ${nonceResponse.body()?.message}")
                    return@launch
                }

                currentNonce = nonceResponse.body()?.nonce ?: ""
                currentTransactionId = nonceResponse.body()?.transactionId ?: ""

                if (currentNonce.isEmpty()) {
                    showError("Invalid nonce received")
                    return@launch
                }

                Log.d(TAG, "Received nonce: $currentNonce, txId: $currentTransactionId")

                // Step 2: Prepare signature object
                binding.tvStatus.text = "Preparing cryptographic signature..."
                
                val signature = withContext(Dispatchers.IO) {
                    securityManager.createSignature()
                }

                if (signature == null) {
                    showError("Failed to create signature object")
                    return@launch
                }

                // Step 3: Show biometric prompt
                binding.tvStatus.text = "Authenticate with fingerprint..."
                showBiometricPrompt(signature)

            } catch (e: Exception) {
                Log.e(TAG, "Payment initiation error", e)
                showError("Payment error: ${e.message}")
            }
        }
    }

    private fun showBiometricPrompt(signature: Signature) {
        val promptInfo = securityManager.createPromptInfo(currentAmount, currentMerchant)
        
        val biometricPrompt = securityManager.createBiometricPrompt(
            activity = this,
            onSuccess = { result ->
                // Biometric authentication succeeded
                handleBiometricSuccess(result, signature)
            },
            onError = { errorCode, errorMessage ->
                // Biometric authentication failed
                binding.tvStatus.text = "Authentication failed: $errorMessage"
                binding.btnAuthorize.isEnabled = true
                binding.progressBar.visibility = android.view.View.GONE
            }
        )

        // Authenticate with CryptoObject containing the signature
        val cryptoObject = BiometricPrompt.CryptoObject(signature)
        biometricPrompt.authenticate(promptInfo, cryptoObject)
    }

    private fun handleBiometricSuccess(result: BiometricPrompt.AuthenticationResult, signature: Signature) {
        binding.tvStatus.text = "Fingerprint verified! Signing transaction..."

        lifecycleScope.launch {
            try {
                // Build transaction payload
                val timestamp = System.currentTimeMillis()
                val payload = buildTransactionPayload(
                    userId, currentTransactionId, currentNonce, 
                    currentAmount, currentMerchant, timestamp
                )

                Log.d(TAG, "Transaction payload: $payload")

                // Sign the transaction
                val signatureString = withContext(Dispatchers.IO) {
                    securityManager.signTransaction(signature, payload.toByteArray())
                }

                if (signatureString == null) {
                    showError("Failed to sign transaction")
                    return@launch
                }

                Log.d(TAG, "Transaction signed: ${signatureString.take(20)}...")

                // Submit to backend
                binding.tvStatus.text = "Verifying transaction..."
                
                val verificationRequest = VerificationRequest(
                    userId = userId,
                    transactionId = currentTransactionId,
                    nonce = currentNonce,
                    amount = currentAmount,
                    merchantId = currentMerchant,
                    timestamp = timestamp,
                    signature = signatureString
                )

                val verificationResponse = withContext(Dispatchers.IO) {
                    apiService.verifyTransaction(verificationRequest)
                }

                if (verificationResponse.isSuccessful && verificationResponse.body()?.approved == true) {
                    binding.tvStatus.text = "Payment approved!"
                    Toast.makeText(this@PaymentActivity, "Payment successful!", Toast.LENGTH_LONG).show()
                    
                    // Return to main activity
                    setResult(RESULT_OK)
                    finish()
                } else {
                    showError("Payment declined: ${verificationResponse.body()?.message}")
                }

            } catch (e: Exception) {
                Log.e(TAG, "Transaction signing error", e)
                showError("Transaction error: ${e.message}")
            } finally {
                binding.progressBar.visibility = android.view.View.GONE
                binding.btnAuthorize.isEnabled = true
            }
        }
    }

    private fun buildTransactionPayload(
        userId: String,
        transactionId: String,
        nonce: String,
        amount: String,
        merchantId: String,
        timestamp: Long
    ): String {
        // Create deterministic payload format
        return "$userId|$transactionId|$nonce|$amount|$merchantId|$timestamp"
    }

    private fun showError(message: String) {
        binding.tvStatus.text = message
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        binding.progressBar.visibility = android.view.View.GONE
        binding.btnAuthorize.isEnabled = true
    }
}
