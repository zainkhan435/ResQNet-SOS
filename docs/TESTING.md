# ResQNet — Testing & Verification Guide

## 1. Test Pyramid

1. **AWS Cloud Handler Unit Tests (`cloud/src/sos_handler`)**
   - JSON schema validation (`v1`, categories including `ACCIDENT`, coordinate bounds, `expiresAt`, `relayPath`, required fields)
   - Idempotent DynamoDB ingestion (`CREATED` vs `DUPLICATE_IGNORED`, including `attachmentKey` and merged `relayPath` / `reachedDevices`)
   - Monotonic `ACK` transitions (`RESPONDER_ACK` -> `RESOLVED`, preventing downgrade)
   - SNS notification triggering on new SOS only (no duplicate alerts on retry)
   - Presigned S3 attachment URL generation (`POST` / `GET /v1/attachments/presign`) & `/v1/config`
   - `GET /sos` filtering and `GET /stats` aggregation
2. **Android JVM Unit & Room Integration Tests (`android/app/src/test`)**
   - Protocol serialization / deserialization (NDJSON) including `ttl`, `expiresAt`, `relayPath`, `attachmentKey`
   - Multi-hop 3-node TCP relay (`MultiHopRelayTest`: simultaneous A -> B -> C and sequential store-and-forward A <-> B then B <-> C with duplicate suppression and `HAVE` back-propagation)
   - Validation, version checks, priority calculation, expiration filtering
   - Room database persistence (`v1 -> v2 -> v3` migration), queries, monotonic local status updates (`QUEUED -> SENT -> DELIVERED -> RELAYED -> ACKNOWLEDGED -> RESOLVED`), and independent cloud status transitions
   - `CloudApiClient` HTTP request/response handling with `MockWebServer`
3. **Live AWS Integration Tests**
   - Executed against deployed API Gateway + Lambda + DynamoDB + S3 + Cognito + SNS + CloudWatch Logs after deployment
4. **Mandatory Multi-Phone Physical Offline Test**
   - Two-phone Wi-Fi Direct + TCP port `8888` exchange with mobile data OFF, Bluetooth OFF, and no Wi-Fi router
   - Three-phone **Device A -> Device B -> Device C** multi-hop relay verification (simultaneous group hub or sequential store-and-forward walk)

---

## 2. Running Automated Tests

### Java Spring Boot Backend Tests (`backend-java/`)
```powershell
mvn -f backend-java\pom.xml test
```

### Flutter UI & Localization Tests (`flutter_ui/`)
```powershell
cd flutter_ui
flutter test
```

### Cloud Backend Tests (Preserved AWS SAM Lambda)
```powershell
cd cloud\src\sos_handler
npm test
```

### Android Unit, Crypto, Migration & Integrated Flutter Tests
```powershell
cd android
.\gradlew.bat testDebugUnitTest assembleDebug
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
   - Open **Cloud Operations Dashboard** (`/v1/dashboard` on the deployed API Gateway) or query `GET /v1/sos` to confirm the exact SOS and `RESOLVED` status are stored in DynamoDB.

---

## 4. Three-Device Offline Multi-Hop Relay Procedure (Device A -> Device B -> Device C)

Android's standard Wi-Fi Direct (`WifiP2pManager`) allows one active Group Owner (`192.168.49.1`) with multiple connected clients, OR sequential peer-to-peer group transitions (store-and-forward). ResQNet supports **both**:

### Option A — Simultaneous Group Hub (Recommended when all 3 phones are within ~30 m)
1. **Device B (Relay Hub):** Open ResQNet -> **Nearby** -> **Discover Peers** -> enable **Participate in multi-hop relay**.
2. **Device A (Citizen)** and **Device C (Responder):** Both tap **Discover Peers** and connect to **Device B** (accept prompts on Device B). Device B becomes Group Owner (`192.168.49.1`), holding two simultaneous TCP sockets on port `8888`.
3. **Device A** sends an Emergency SOS -> Confirm on the **Emergency Tracking** screen:
   - Device A sends `SOS(ttl=4, relayPath=[A])` to Device B.
   - Device B stores it in Room, decrements `ttl=3`, appends itself (`relayPath=[A, B]`), and automatically forwards it to Device C over the second TCP socket.
   - Device C receives `SOS(ttl=3, relayPath=[A, B])`, updates `relayPath=[A, B, C]`, and returns `HAVE` / `ACK`, which Device B propagates back to Device A.

### Option B — Sequential Store-and-Forward Walk (Beyond Single-Hop Wi-Fi Direct Range)
1. Connect **Device A <-> Device B**; send SOS on Device A -> observe **Delivered to Peer** (`B`), then disconnect Wi-Fi Direct.
2. Physically carry **Device B** into range of **Device C**, and connect **Device B <-> Device C**.
3. Upon TCP socket handshake (and every 15s while connected), Device B's store-and-forward retry engine (`retryPendingOutboundOverTcp`) automatically forwards unacknowledged, non-expired SOS records with `ttl > 1` to Device C, updating **Forwarded Through Relay** and **`reachedDevices`**.
4. **Duplicate & Loop Check:** Sending the same SOS again or reconnecting A <-> B suppresses duplicates via the UUID `id` primary key and `relayPath` loop detection.

---

## 5. Automatic BLE Notification & End-to-End Physical Acceptance Tests (Tests 1–6)

Before starting, open **ResQNet -> Profile & Settings -> Battery** on all 3 phones and allow unrestricted background operation (recommended for reliable screen-off BLE scanning). Turn **Bluetooth ON**, **Wi-Fi ON** (disconnected from any internet router), and **Mobile Data OFF**.

1. **TEST 1 (Automatic BLE Emergency Alert Without Manual Connection):**
   - Device B stays on Home or locked screen (do NOT open Nearby Devices or pair anything manually).
   - Device A sends an SOS -> confirms BLE broadcast starts (`Beacon Broadcast`).
   - **Expected:** Device B automatically sounds/vibrates and displays `RESQNET EMERGENCY ALERT` notification with category, priority, beacon tag, and timestamp.
2. **TEST 2 (Tap Notification to Receive Complete SOS):**
   - Tap the `RESQNET EMERGENCY ALERT` notification on Device B (accept the one-tap Android Wi-Fi Direct system dialog if OS displays it).
   - **Expected:** Device B navigates to Nearby Devices, auto-links over Wi-Fi Direct TCP, retrieves and saves the complete SOS (`BLE Detected` + `Delivered to Peer`), and records it in Room History.
3. **TEST 3 (Device A -> B -> C Multi-Hop Relay):**
   - Device C has Bluetooth & Wi-Fi ON with ResQNet running.
   - **Expected:** Device B relays both the BLE beacon (`isRelayed=true`) and full SOS payload over TCP to Device C, updating `relayPath = [A, B, C]`.
4. **TEST 4 (No Internet Operation):**
   - Mobile data/router internet remains OFF on A, B, and C.
   - **Expected:** All Room saves, BLE notifications, Wi-Fi Direct transfers, and relay forwarding continue operating cleanly while Cloud Sync shows `Pending AWS Sync`.
5. **TEST 5 (Automatic AWS Synchronization on Internet Return):**
   - Re-enable internet on A, B, or C.
   - **Expected:** WorkManager triggers `PENDING -> SYNCING -> SYNCED_TO_AWS`, DynamoDB records `relayPath` / `reachedDevices`, S3 stores optional photo attachments, and SNS notifies verified test subscribers.
6. **TEST 6 (Disconnect & Reconnect Retry Without Duplicates):**
   - Disconnect Wi-Fi Direct while Device A has an unacknowledged SOS, then reconnect A <-> B later.
   - **Expected:** Pending SOS transfers cleanly without creating duplicate rows on B/C/AWS.
