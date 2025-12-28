package com.securepay.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.securepay.biometric.BiometricSecurityManager
import com.securepay.databinding.ActivityEnrollmentBinding
import com.securepay.network.EnrollmentRequest
import com.securepay.network.PaymentApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Enrollment activity for registering user's fingerprint-bound key with backend.
 */
class EnrollmentActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEnrollmentBinding
    private lateinit var securityManager: BiometricSecurityManager
    private lateinit var apiService: PaymentApiService
    private var deviceId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEnrollmentBinding.inflate(layoutInflater)
        setContentView(binding.root)

        securityManager = BiometricSecurityManager(this)
        apiService = PaymentApiService.create()
        
        // Generate or retrieve device ID
        deviceId = getDeviceId()

        setupUI()
        checkBiometricAvailability()
    }

    private fun setupUI() {
        binding.btnEnroll.setOnClickListener {
            performEnrollment()
        }

        binding.btnSkip.setOnClickListener {
            navigateToMain()
        }
    }

    private fun checkBiometricAvailability() {
        when (securityManager.isBiometricAvailable()) {
            BiometricSecurityManager.BiometricStatus.AVAILABLE -> {
                binding.tvStatus.text = "Fingerprint sensor ready"
                binding.btnEnroll.isEnabled = true
            }
            BiometricSecurityManager.BiometricStatus.NO_HARDWARE -> {
                binding.tvStatus.text = "No fingerprint sensor detected"
                binding.btnEnroll.isEnabled = false
            }
            BiometricSecurityManager.BiometricStatus.NOT_ENROLLED -> {
                binding.tvStatus.text = "No fingerprints enrolled. Please enroll in Settings."
                binding.btnEnroll.isEnabled = false
                binding.btnSettings.visibility = android.view.View.VISIBLE
                binding.btnSettings.setOnClickListener {
                    startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                }
            }
            else -> {
                binding.tvStatus.text = "Biometric authentication unavailable"
                binding.btnEnroll.isEnabled = false
            }
        }
    }

    private fun performEnrollment() {
        binding.btnEnroll.isEnabled = false
        binding.progressBar.visibility = android.view.View.VISIBLE
        binding.tvStatus.text = "Generating secure key..."

        lifecycleScope.launch {
            try {
                // Step 1: Generate hardware-backed key
                val keyGenerated = withContext(Dispatchers.IO) {
                    securityManager.generateBiometricBoundKey()
                }

                if (!keyGenerated) {
                    showError("Failed to generate secure key")
                    return@launch
                }

                binding.tvStatus.text = "Retrieving public key..."

                // Step 2: Get public key
                val publicKey = withContext(Dispatchers.IO) {
                    securityManager.getPublicKey()
                }

                if (publicKey == null) {
                    showError("Failed to retrieve public key")
                    return@launch
                }

                binding.tvStatus.text = "Registering with backend..."

                // Step 3: Register with backend
                val request = EnrollmentRequest(deviceId, publicKey)
                val response = withContext(Dispatchers.IO) {
                    apiService.enrollUser(request)
                }

                if (response.isSuccessful && response.body()?.success == true) {
                    val userId = response.body()?.userId ?: ""
                    saveUserId(userId)
                    
                    binding.tvStatus.text = "Enrollment successful!"
                    Toast.makeText(this@EnrollmentActivity, "Enrolled successfully", Toast.LENGTH_SHORT).show()
                    
                    // Navigate to main activity
                    navigateToMain()
                } else {
                    showError("Backend registration failed: ${response.body()?.message}")
                }

            } catch (e: Exception) {
                showError("Enrollment error: ${e.message}")
            } finally {
                binding.progressBar.visibility = android.view.View.GONE
                binding.btnEnroll.isEnabled = true
            }
        }
    }

    private fun showError(message: String) {
        binding.tvStatus.text = message
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun getDeviceId(): String {
        val prefs = getSharedPreferences("SecurePayPrefs", MODE_PRIVATE)
        var id = prefs.getString("device_id", null)
        if (id == null) {
            id = UUID.randomUUID().toString()
            prefs.edit().putString("device_id", id).apply()
        }
        return id
    }

    private fun saveUserId(userId: String) {
        getSharedPreferences("SecurePayPrefs", MODE_PRIVATE)
            .edit()
            .putString("user_id", userId)
            .putBoolean("is_enrolled", true)
            .apply()
    }

    private fun navigateToMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
