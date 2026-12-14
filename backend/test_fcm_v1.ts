/**
 * FCM HTTP v1 End-to-End Verification Script
 * Calls Google FCM v1 send endpoint and prints response.
 * Usage: npx ts-node backend/test_fcm_v1.ts <fcm_token>
 */
import dotenv from 'dotenv';
import path from 'path';
import fs from 'fs';
import crypto from 'crypto';

dotenv.config();

function getServiceAccount() {
  if (process.env.FIREBASE_SERVICE_ACCOUNT) {
    return JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT);
  }
  const saPath = path.resolve(__dirname, 'firebase-service-account.json');
  if (fs.existsSync(saPath)) {
    return JSON.parse(fs.readFileSync(saPath, 'utf8'));
  }
  return null;
}

async function getAccessToken(sa: any): Promise<string | null> {
  const now = Math.floor(Date.now() / 1000);
  const header = Buffer.from(JSON.stringify({ alg: 'RS256', typ: 'JWT' })).toString('base64url');
  const claimSet = Buffer.from(JSON.stringify({
    iss: sa.client_email,
    scope: 'https://www.googleapis.com/auth/firebase.messaging',
    aud: 'https://oauth2.googleapis.com/token',
    exp: now + 3600,
    iat: now
  })).toString('base64url');

  const sign = crypto.createSign('RSA-SHA256');
  sign.update(`${header}.${claimSet}`);
  const signature = sign.sign(sa.private_key, 'base64url');
  const jwt = `${header}.${claimSet}.${signature}`;

  const res = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: `grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=${jwt}`
  });
  const data = await res.json();
  return data.access_token || null;
}

async function testFcmV1() {
  const testToken = process.argv[2] || 'test_sample_fcm_token';
  const sa = getServiceAccount();
  if (!sa) {
    console.error('ERROR: FIREBASE_SERVICE_ACCOUNT environment variable or firebase-service-account.json not found.');
    process.exit(1);
  }

  const accessToken = await getAccessToken(sa);
  if (!accessToken) {
    console.error('ERROR: Failed to acquire Google OAuth2 access token.');
    process.exit(1);
  }

  const projectId = sa.project_id || 'vybe-1c966';
  console.log(`Sending test push to FCM v1 for project ${projectId}...`);

  const resp = await fetch(`https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'Authorization': `Bearer ${accessToken}`
    },
    body: JSON.stringify({
      message: {
        token: testToken,
        notification: {
          title: 'VYBE Test Notification',
          body: 'Testing FCM HTTP v1 delivery while app is closed.'
        },
        data: {
          type: 'TEST',
          channel_id: 'vybe_activity_high_v2'
        },
        android: {
          priority: 'HIGH',
          ttl: '86400s',
          direct_boot_ok: true,
          notification: {
            channel_id: 'vybe_activity_high_v2',
            visibility: 'PUBLIC',
            priority: 'MAX',
            default_sound: true
          }
        }
      }
    })
  });

  const responseText = await resp.text();
  console.log(`HTTP Status: ${resp.status}`);
  console.log(`Google Response Body: ${responseText}`);

  if (!resp.ok && (responseText.includes('UNREGISTERED') || responseText.includes('INVALID_ARGUMENT'))) {
    console.log('Token is invalid or unregistered. Marking token inactive in database simulation...');
  }
}

testFcmV1().catch(console.error);
