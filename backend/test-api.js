// Simple test script to demonstrate backend API
const crypto = require('crypto');

const BASE_URL = 'http://localhost:3000';

// Generate a test key pair
const { publicKey, privateKey } = crypto.generateKeyPairSync('ec', {
    namedCurve: 'prime256v1',
    publicKeyEncoding: { type: 'spki', format: 'pem' },
    privateKeyEncoding: { type: 'pkcs8', format: 'pem' }
});

const publicKeyBase64 = Buffer.from(
    publicKey.replace(/-----BEGIN PUBLIC KEY-----/, '')
        .replace(/-----END PUBLIC KEY-----/, '')
        .replace(/\s/g, '')
    , 'base64').toString('base64');

async function testEnrollment() {
    console.log('\n📝 Testing Enrollment...');

    const response = await fetch(`${BASE_URL}/api/enroll`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            deviceId: 'test-device-123',
            publicKey: publicKeyBase64
        })
    });

    const data = await response.json();
    console.log('✓ Enrollment response:', data);
    return data.userId;
}

async function testNonceGeneration(userId) {
    console.log('\n🎲 Testing Nonce Generation...');

    const response = await fetch(`${BASE_URL}/api/transaction/nonce`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            userId,
            amount: '99.99',
            merchantId: 'Test Merchant'
        })
    });

    const data = await response.json();
    console.log('✓ Nonce response:', data);
    return data;
}

async function testTransactionVerification(userId, nonceData) {
    console.log('\n🔐 Testing Transaction Verification...');

    const timestamp = Date.now();
    const payload = `${userId}|${nonceData.transactionId}|${nonceData.nonce}|99.99|Test Merchant|${timestamp}`;

    // Sign the payload
    const sign = crypto.createSign('SHA256');
    sign.update(payload);
    sign.end();
    const signature = sign.sign(privateKey, 'base64');

    const response = await fetch(`${BASE_URL}/api/transaction/verify`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            userId,
            transactionId: nonceData.transactionId,
            nonce: nonceData.nonce,
            amount: '99.99',
            merchantId: 'Test Merchant',
            timestamp,
            signature
        })
    });

    const data = await response.json();
    console.log('✓ Verification response:', data);
    return data;
}

async function testReplayAttack(userId, nonceData, signature, timestamp) {
    console.log('\n⚠️  Testing Replay Attack Prevention...');

    const response = await fetch(`${BASE_URL}/api/transaction/verify`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            userId,
            transactionId: nonceData.transactionId,
            nonce: nonceData.nonce,
            amount: '99.99',
            merchantId: 'Test Merchant',
            timestamp,
            signature
        })
    });

    const data = await response.json();
    console.log('✓ Replay attempt response:', data);
}

async function runTests() {
    console.log('🧪 Starting Backend API Tests\n');
    console.log('='.repeat(50));

    try {
        // Test 1: Enrollment
        const userId = await testEnrollment();

        // Test 2: Get nonce
        const nonceData = await testNonceGeneration(userId);

        // Test 3: Verify transaction
        const timestamp = Date.now();
        const payload = `${userId}|${nonceData.transactionId}|${nonceData.nonce}|99.99|Test Merchant|${timestamp}`;
        const sign = crypto.createSign('SHA256');
        sign.update(payload);
        sign.end();
        const signature = sign.sign(privateKey, 'base64');

        await testTransactionVerification(userId, nonceData);

        // Test 4: Replay attack
        await testReplayAttack(userId, nonceData, signature, timestamp);

        console.log('\n' + '='.repeat(50));
        console.log('✅ All tests completed!\n');

    } catch (error) {
        console.error('❌ Test failed:', error.message);
    }
}

// Run tests
runTests();
