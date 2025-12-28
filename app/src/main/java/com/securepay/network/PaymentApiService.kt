package com.securepay.network

import com.securepay.security.SecurityConstants
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import java.util.concurrent.TimeUnit

/**
 * API service for backend communication.
 */
interface PaymentApiService {

    @POST("/api/enroll")
    suspend fun enrollUser(@Body request: EnrollmentRequest): Response<EnrollmentResponse>

    @POST("/api/transaction/nonce")
    suspend fun getNonce(@Body request: NonceRequest): Response<NonceResponse>

    @POST("/api/transaction/verify")
    suspend fun verifyTransaction(@Body request: VerificationRequest): Response<VerificationResponse>

    companion object {
        fun create(): PaymentApiService {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BODY
            }

            val client = OkHttpClient.Builder()
                .addInterceptor(logging)
                .connectTimeout(SecurityConstants.TRANSACTION_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .readTimeout(SecurityConstants.TRANSACTION_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .build()

            val retrofit = Retrofit.Builder()
                .baseUrl(SecurityConstants.API_BASE_URL)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build()

            return retrofit.create(PaymentApiService::class.java)
        }
    }
}

// Request/Response models
data class EnrollmentRequest(
    val deviceId: String,
    val publicKey: String
)

data class EnrollmentResponse(
    val success: Boolean,
    val userId: String?,
    val message: String
)

data class NonceRequest(
    val userId: String,
    val amount: String,
    val merchantId: String
)

data class NonceResponse(
    val success: Boolean,
    val nonce: String?,
    val transactionId: String?,
    val message: String
)

data class VerificationRequest(
    val userId: String,
    val transactionId: String,
    val nonce: String,
    val amount: String,
    val merchantId: String,
    val timestamp: Long,
    val signature: String
)

data class VerificationResponse(
    val success: Boolean,
    val approved: Boolean,
    val message: String,
    val transactionId: String?
)
