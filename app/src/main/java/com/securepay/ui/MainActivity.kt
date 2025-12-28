package com.securepay.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.securepay.biometric.BiometricSecurityManager
import com.securepay.databinding.ActivityMainBinding

/**
 * Main activity - entry point for the application.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var securityManager: BiometricSecurityManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        securityManager = BiometricSecurityManager(this)

        checkEnrollmentStatus()
        setupUI()
    }

    private fun checkEnrollmentStatus() {
        val prefs = getSharedPreferences("SecurePayPrefs", MODE_PRIVATE)
        val isEnrolled = prefs.getBoolean("is_enrolled", false)
        val userId = prefs.getString("user_id", "")

        if (!isEnrolled || userId.isNullOrEmpty() || !securityManager.isEnrolled()) {
            // Not enrolled, redirect to enrollment
            startActivity(Intent(this, EnrollmentActivity::class.java))
            finish()
            return
        }

        binding.tvUserId.text = "User ID: $userId"
    }

    private fun setupUI() {
        // Sample payment scenarios
        binding.btnPayment1.setOnClickListener {
            startPayment("25.99", "Coffee Shop")
        }

        binding.btnPayment2.setOnClickListener {
            startPayment("149.99", "Electronics Store")
        }

        binding.btnPayment3.setOnClickListener {
            startPayment("1299.00", "Premium Retailer")
        }

        binding.btnReEnroll.setOnClickListener {
            // Clear enrollment and restart
            getSharedPreferences("SecurePayPrefs", MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
            
            startActivity(Intent(this, EnrollmentActivity::class.java))
            finish()
        }
    }

    private fun startPayment(amount: String, merchant: String) {
        val intent = Intent(this, PaymentActivity::class.java).apply {
            putExtra(PaymentActivity.EXTRA_AMOUNT, amount)
            putExtra(PaymentActivity.EXTRA_MERCHANT, merchant)
        }
        startActivity(intent)
    }
}
