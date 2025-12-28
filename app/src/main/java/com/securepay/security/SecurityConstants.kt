package com.securepay.security

import android.security.keystore.KeyProperties

/**
 * Security constants for the biometric payment system.
 * These define the cryptographic algorithms and key configurations.
 */
object SecurityConstants {
    
    // Android Keystore provider
    const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    
    // Key alias for payment signing key
    const val PAYMENT_KEY_ALIAS = "secure_payment_key"
    
    // Signature algorithm: ECDSA with SHA-256
    const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
    
    // Key algorithm: Elliptic Curve
    const val KEY_ALGORITHM = KeyProperties.KEY_ALGORITHM_EC
    
    // Signature padding
    const val SIGNATURE_PADDING = KeyProperties.SIGNATURE_PADDING_NONE
    
    // Digest algorithm
    const val DIGEST_ALGORITHM = KeyProperties.DIGEST_SHA256
    
    // Key size for EC keys (256-bit curve)
    const val KEY_SIZE = 256
    
    // Biometric authentication validity duration (seconds)
    // Set to -1 to require authentication for every use
    const val AUTH_VALIDITY_DURATION = -1
    
    // Require strong biometric authentication (Class 3)
    const val REQUIRE_STRONG_BIOMETRIC = true
    
    // Backend API base URL (change to your server)
    const val API_BASE_URL = "http://10.0.2.2:3000" // Android emulator localhost
    
    // Transaction timeout (milliseconds)
    const val TRANSACTION_TIMEOUT_MS = 30000L
}
