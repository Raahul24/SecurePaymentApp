const express = require('express');
const bodyParser = require('body-parser');
const cors = require('cors');
const crypto = require('crypto');

const app = express();
const PORT = 3000;

// Middleware
app.use(cors());
app.use(bodyParser.json());

// In-memory databases (replace with real DB in production)
const users = new Map(); // userId -> { deviceId, publicKey }
const nonces = new Map(); // nonce -> { userId, transactionId, timestamp, used }
const transactions = new Map(); // transactionId -> { details }

/**
 * Enrollment endpoint
 * Registers a user's public key
 */
app.post('/api/enroll', (req, res) => {
    try {
        const { deviceId, publicKey } = req.body;

        if (!deviceId || !publicKey) {
            return res.status(400).json({
                success: false,
                message: 'Missing deviceId or publicKey'
            });
        }

        // Generate user ID
        const userId = crypto.randomBytes(16).toString('hex');

        // Store user
        users.set(userId, {
            deviceId,
            publicKey,
            enrolledAt: Date.now()
        });

        console.log(`✓ User enrolled: ${userId}`);

        res.json({
            success: true,
            userId,
            message: 'Enrollment successful'
        });

    } catch (error) {
        console.error('Enrollment error:', error);
        res.status(500).json({
            success: false,
            message: 'Internal server error'
        });
    }
});

/**
 * Nonce generation endpoint
 * Creates a unique nonce for transaction signing
 */
app.post('/api/transaction/nonce', (req, res) => {
    try {
        const { userId, amount, merchantId } = req.body;

        if (!userId || !amount || !merchantId) {
            return res.status(400).json({
                success: false,
                message: 'Missing required fields'
            });
        }

        // Verify user exists
        if (!users.has(userId)) {
            return res.status(404).json({
                success: false,
                message: 'User not found'
            });
        }

        // Generate cryptographically secure nonce
        const nonce = crypto.randomBytes(32).toString('hex');
        const transactionId = crypto.randomBytes(16).toString('hex');

        // Store nonce with metadata
        nonces.set(nonce, {
            userId,
            transactionId,
            amount,
            merchantId,
            timestamp: Date.now(),
            used: false,
            expiresAt: Date.now() + 300000 // 5 minutes
        });

        console.log(`✓ Nonce generated for user ${userId}: ${nonce.substring(0, 16)}...`);

        res.json({
            success: true,
            nonce,
            transactionId,
            message: 'Nonce generated'
        });

    } catch (error) {
        console.error('Nonce generation error:', error);
        res.status(500).json({
            success: false,
            message: 'Internal server error'
        });
    }
});

/**
 * Transaction verification endpoint
 * Verifies the signature and approves/declines payment
 */
app.post('/api/transaction/verify', (req, res) => {
    try {
        const { userId, transactionId, nonce, amount, merchantId, timestamp, signature } = req.body;

        // Validate required fields
        if (!userId || !transactionId || !nonce || !amount || !merchantId || !timestamp || !signature) {
            return res.status(400).json({
                success: false,
                approved: false,
                message: 'Missing required fields'
            });
        }

        // Check if user exists
        const user = users.get(userId);
        if (!user) {
            return res.status(404).json({
                success: false,
                approved: false,
                message: 'User not found'
            });
        }

        // Check if nonce exists and is valid
        const nonceData = nonces.get(nonce);
        if (!nonceData) {
            return res.status(400).json({
                success: false,
                approved: false,
                message: 'Invalid nonce'
            });
        }

        // Check if nonce has already been used (replay attack prevention)
        if (nonceData.used) {
            console.warn(`⚠ Replay attack detected! Nonce already used: ${nonce.substring(0, 16)}...`);
            return res.status(400).json({
                success: false,
                approved: false,
                message: 'Nonce already used (replay attack detected)'
            });
        }

        // Check if nonce has expired
        if (Date.now() > nonceData.expiresAt) {
            return res.status(400).json({
                success: false,
                approved: false,
                message: 'Nonce expired'
            });
        }

        // Verify nonce belongs to this user and transaction
        if (nonceData.userId !== userId || nonceData.transactionId !== transactionId) {
            return res.status(400).json({
                success: false,
                approved: false,
                message: 'Nonce mismatch'
            });
        }

        // Reconstruct the transaction payload (must match client-side format)
        const payload = `${userId}|${transactionId}|${nonce}|${amount}|${merchantId}|${timestamp}`;

        // Verify signature
        const publicKeyPem = convertPublicKeyToPEM(user.publicKey);
        const verifier = crypto.createVerify('SHA256');
        verifier.update(payload);
        verifier.end();

        const signatureBuffer = Buffer.from(signature, 'base64');
        const isValid = verifier.verify(publicKeyPem, signatureBuffer);

        if (!isValid) {
            console.warn(`⚠ Invalid signature for transaction ${transactionId}`);
            return res.json({
                success: true,
                approved: false,
                message: 'Invalid signature'
            });
        }

        // Mark nonce as used
        nonceData.used = true;
        nonces.set(nonce, nonceData);

        // Store transaction
        transactions.set(transactionId, {
            userId,
            amount,
            merchantId,
            timestamp,
            approvedAt: Date.now()
        });

        console.log(`✓ Payment approved: ${transactionId} - $${amount} to ${merchantId}`);

        res.json({
            success: true,
            approved: true,
            message: 'Payment approved',
            transactionId
        });

    } catch (error) {
        console.error('Verification error:', error);
        res.status(500).json({
            success: false,
            approved: false,
            message: 'Internal server error'
        });
    }
});

/**
 * Convert Base64 public key to PEM format
 */
function convertPublicKeyToPEM(base64PublicKey) {
    const header = '-----BEGIN PUBLIC KEY-----\n';
    const footer = '\n-----END PUBLIC KEY-----';
    
    // Split into 64-character lines
    const body = base64PublicKey.match(/.{1,64}/g).join('\n');
    
    return header + body + footer;
}

/**
 * Cleanup expired nonces (run periodically)
 */
setInterval(() => {
    const now = Date.now();
    let cleaned = 0;
    
    for (const [nonce, data] of nonces.entries()) {
        if (now > data.expiresAt) {
            nonces.delete(nonce);
            cleaned++;
        }
    }
    
    if (cleaned > 0) {
        console.log(`🧹 Cleaned ${cleaned} expired nonces`);
    }
}, 60000); // Every minute

// Start server
app.listen(PORT, () => {
    console.log(`\n🔐 Secure Payment Backend Server`);
    console.log(`📡 Running on http://localhost:${PORT}`);
    console.log(`\n✓ Endpoints:`);
    console.log(`  POST /api/enroll`);
    console.log(`  POST /api/transaction/nonce`);
    console.log(`  POST /api/transaction/verify`);
    console.log(`\n⏳ Waiting for requests...\n`);
});
