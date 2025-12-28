# Secure Payment App - Fingerprint Liveness Detection

A production-ready Android application implementing fingerprint-based liveness detection for payment authorization using hardware-backed biometric authentication.

## 🔐 Security Features

- **Hardware-Backed Keys**: All cryptographic keys stored in Android Keystore
- **Biometric-Bound Authentication**: Keys only accessible after live fingerprint verification
- **Liveness Detection**: Uses device fingerprint sensor's built-in liveness checks
- **Replay Attack Prevention**: Unique nonces for every transaction
- **No Data Leakage**: Raw fingerprint data never leaves the device
- **One-Time Signatures**: Each payment generates a unique cryptographic signature

## 📋 Requirements

### Android App
- Android device with fingerprint sensor (physical device required)
- Android 9.0 (API 28) or higher
- Enrolled fingerprints in device settings
- Hardware-backed keystore support

### Backend Server
- Node.js 14+ and npm
- Network connectivity between device and server

## 🚀 Setup Instructions

### 1. Backend Server Setup

```bash
cd backend
npm install
npm start
```

The server will start on `http://localhost:3000`

**Endpoints:**
- `POST /api/enroll` - Register user's public key
- `POST /api/transaction/nonce` - Get transaction nonce
- `POST /api/transaction/verify` - Verify signed transaction

### 2. Android App Setup

#### Option A: Android Studio
1. Open the project in Android Studio
2. Update `SecurityConstants.kt` with your backend URL:
   ```kotlin
   const val API_BASE_URL = "http://YOUR_SERVER_IP:3000"
   ```
3. Connect your Android device via USB
4. Enable USB debugging on the device
5. Run the app from Android Studio

#### Option B: Command Line
```bash
cd SecurePaymentApp
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

## 📱 Usage Flow

### First-Time Enrollment

1. **Launch App**: Open the app on your device
2. **Biometric Check**: App verifies fingerprint sensor availability
3. **Generate Key**: Tap "Enroll Fingerprint" to create hardware-backed key
4. **Register**: Public key is sent to backend, user ID is returned
5. **Complete**: You're now enrolled and ready to make payments

### Making a Payment

1. **Select Payment**: Choose a payment option from the main screen
2. **Review Details**: Verify amount and merchant information
3. **Authorize**: Tap "Authorize with Fingerprint"
4. **Nonce Fetch**: App requests unique nonce from backend
5. **Biometric Prompt**: System shows fingerprint authentication dialog
6. **Authenticate**: Place finger on sensor for liveness detection
7. **Sign Transaction**: Upon successful authentication, transaction is signed
8. **Verify**: Backend verifies signature and approves payment
9. **Complete**: Payment confirmation displayed

## 🔒 Security Architecture

### Enrollment Phase
```
1. User initiates enrollment
2. Android Keystore generates EC key pair (secp256r1)
3. Private key bound to biometric authentication
4. Public key extracted and sent to backend
5. Backend stores public key with user ID
```

### Payment Phase
```
1. App requests nonce from backend
2. Backend generates cryptographic nonce
3. App triggers BiometricPrompt with transaction details
4. User authenticates with fingerprint (liveness check)
5. Hardware-backed key unlocked by successful authentication
6. Transaction payload signed with private key
7. Signature sent to backend
8. Backend verifies signature with stored public key
9. Backend marks nonce as used (prevents replay)
10. Payment approved/declined
```

### Key Security Properties

| Property | Implementation |
|----------|----------------|
| **Liveness Detection** | Hardware fingerprint sensor with sub-dermal checks |
| **Key Storage** | Android Keystore (TEE/Secure Enclave) |
| **Key Access** | Requires biometric auth for every use |
| **Replay Prevention** | One-time nonces tracked by backend |
| **Data Privacy** | No raw biometric data transmitted |
| **Algorithm** | ECDSA with SHA-256 on P-256 curve |

## 🧪 Testing

### Test Scenarios

1. **Successful Payment**
   - Enroll fingerprint
   - Select payment
   - Authenticate with enrolled finger
   - Verify payment approved

2. **Replay Attack Prevention**
   - Capture a valid transaction signature
   - Attempt to reuse it
   - Verify backend rejects with "Nonce already used"

3. **Wrong Fingerprint**
   - Attempt payment with non-enrolled finger
   - Verify authentication fails
   - Verify payment not processed

4. **Expired Nonce**
   - Request nonce
   - Wait 5+ minutes
   - Attempt to use expired nonce
   - Verify backend rejects

## 📂 Project Structure

```
SecurePaymentApp/
├── app/
│   ├── src/main/
│   │   ├── java/com/securepay/
│   │   │   ├── biometric/
│   │   │   │   └── BiometricSecurityManager.kt
│   │   │   ├── network/
│   │   │   │   └── PaymentApiService.kt
│   │   │   ├── security/
│   │   │   │   └── SecurityConstants.kt
│   │   │   └── ui/
│   │   │       ├── MainActivity.kt
│   │   │       ├── EnrollmentActivity.kt
│   │   │       └── PaymentActivity.kt
│   │   ├── res/
│   │   │   └── layout/
│   │   │       ├── activity_main.xml
│   │   │       ├── activity_enrollment.xml
│   │   │       └── activity_payment.xml
│   │   └── AndroidManifest.xml
│   └── build.gradle.kts
├── backend/
│   ├── server.js
│   └── package.json
└── README.md
```

## 🔧 Configuration

### Android App (`SecurityConstants.kt`)
```kotlin
const val API_BASE_URL = "http://10.0.2.2:3000" // Emulator localhost
const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
const val KEY_SIZE = 256
const val TRANSACTION_TIMEOUT_MS = 30000L
```

### Backend Server (`server.js`)
```javascript
const PORT = 3000;
const NONCE_EXPIRY = 300000; // 5 minutes
```

## ⚠️ Production Considerations

### For Production Deployment:

1. **Backend**
   - Replace in-memory storage with persistent database
   - Add user authentication (OAuth, JWT)
   - Implement rate limiting
   - Add HTTPS/TLS encryption
   - Deploy to cloud infrastructure
   - Add monitoring and logging

2. **Android App**
   - Implement certificate pinning
   - Add ProGuard/R8 obfuscation
   - Enable code signing
   - Add crash reporting (Firebase Crashlytics)
   - Implement proper error handling
   - Add analytics

3. **Security**
   - Conduct security audit
   - Implement device attestation (SafetyNet/Play Integrity)
   - Add root/jailbreak detection
   - Implement transaction limits
   - Add fraud detection

## 📄 License

This is a demonstration project for educational purposes.

## 🤝 Support

For issues or questions, please refer to the architecture documentation in `fingerprint_payment_system.md`.
