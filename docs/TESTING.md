# ResQNet — Testing & Verification Guide

## 1. Test Pyramid

1. **AWS Cloud Handler Unit Tests (`cloud/src/sos_handler`)**
   - JSON schema validation (`v1`, categories, coordinate bounds, required fields)
   - Idempotent DynamoDB ingestion (`CREATED` vs `DUPLICATE_IGNORED`)
   - Monotonic `ACK` transitions (`RESPONDER_ACK` → `RESOLVED`, preventing downgrade)
   - SNS notification triggering on new SOS only (no duplicate alerts on retry)
   - `GET /sos` filtering and `GET /stats` aggregation
2. **Android JVM Unit & Room Integration Tests (`android/app/src/test`)**
   - Protocol serialization / deserialization (NDJSON)
   - Validation, version checks, priority calculation
   - Duplicate suppression and TTL decrement logic
   - Room database persistence, queries, monotonic local status updates, and independent cloud status transitions
   - `CloudApiClient` HTTP request/response handling with `MockWebServer`
3. **Live AWS Integration Tests**
   - Executed against deployed API Gateway + Lambda + DynamoDB + SNS + CloudWatch Logs after deployment
4. **Mandatory Two-Phone Physical Offline Test**
   - Real hardware Wi-Fi Direct + TCP port `8888` exchange with mobile data OFF, Bluetooth OFF, and no Wi-Fi router

---

## 2. Running Automated Tests

### Cloud Backend Tests
```powershell
cd cloud\src\sos_handler
npm test
```

### Android Unit Tests
```powershell
cd android
.\gradlew.bat testDebugUnitTest
```

---

## 3. Mandatory Physical Two-Phone Offline Demonstration Procedure

### Pre-Flight Checklist (Both Phones)
- Install the built APK (`android/app/build/outputs/apk/debug/app-debug.apk`) on **Phone A** and **Phone B**.
- On **both phones**:
  - Turn **Mobile Data OFF** (or enable Airplane Mode, then re-enable **Wi-Fi**).
  - Turn **Bluetooth OFF**.
  - **Forget / disconnect** from any existing Wi-Fi router (Wi-Fi must be ON, but not associated to an access point).
  - Enable **Location Services (GPS)** in Android system settings (required by Android OS for `WifiP2pManager` peer discovery).
  - Open **ResQNet** and grant Nearby Wi-Fi Devices & Location permissions when prompted.

### Step-by-Step Execution
1. **Phone B (Responder):**
   - Select **Responder** role.
   - Navigate to **Nearby Devices** → tap **Discover Peers**.
2. **Phone A (Citizen):**
   - Select **Citizen** role.
   - Navigate to **Nearby Devices** → tap **Discover Peers**.
   - Tap Phone B in the discovered peers list → tap **Connect** (accept the Wi-Fi Direct invitation prompt on Phone B if Android displays one).
3. **Verify P2P & TCP Connection (Both Phones):**
   - Open **Wi-Fi Direct Connection** screen.
   - Confirm Group Owner (`192.168.49.1`) vs Client role, green **TCP Connected (Port 8888)** status, and exchanged `HELLO` peer identity.
4. **Send SOS (Phone A):**
   - Go to **Citizen Home** → tap **SEND EMERGENCY SOS**.
   - Choose category (e.g., `TRAPPED`), set affected `3`, injured `1`, description `"Flooding in basement, need rescue"`, attach location if available, and tap **TRANSMIT SOS**.
   - Observe local lifecycle move `QUEUED` → `SENT` (and `DELIVERED` after peer `HAVE` sync), while Cloud Sync shows `PENDING` (no internet).
5. **Receive & Acknowledge SOS (Phone B):**
   - Observe the incoming SOS appear on **Responder Dashboard** sorted by priority.
   - Open **Emergency Details** → inspect payload, counts, and coordinates.
   - Tap **Acknowledge Emergency**.
   - Verify Phone A's SOS confirmation & history screen updates automatically to **`ACKNOWLEDGED`**.
   - Tap **Mark Resolved** on Phone B and verify both devices show **`RESOLVED`**.
6. **Automatic Cloud Sync Verification:**
   - Re-enable Mobile Data or connect Phone A or Phone B to a Wi-Fi network with internet access.
   - Open **Cloud Sync Status** (or wait for `WorkManager` trigger).
   - Observe `PENDING` → `SYNCING` → `SYNCED`.
   - Open **Cloud Operations Dashboard** (`cloud/dashboard/index.html`) or query `GET /v1/sos` to confirm the exact SOS and `RESOLVED` status are stored in DynamoDB.
