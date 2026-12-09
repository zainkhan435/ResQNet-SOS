# ResQNet — Offline Emergency SOS Communication System

**ResQNet** is an offline-first emergency communication platform built for disaster scenarios (floods, earthquakes, fires, landslides, and cellular outages) where mobile networks and internet access are unavailable.

Citizens trigger structured, severity-scored **SOS alerts** with **automatic BLE emergency beacon broadcasting** (`0xFE99`), alerting nearby ResQNet devices immediately via high-priority notification without requiring manual Bluetooth pairing or opening Nearby Devices first. Full SOS messages and **`ACK` (`RESPONDER_ACK` / `RESOLVED`)** updates transfer over **Wi-Fi Direct (`WifiP2pManager`)** and **bidirectional TCP sockets (`Port 8888`)** across **Device A → Device B → Device C** hops with **zero internet, zero cellular signal, and zero Wi-Fi routers**. When any device regains internet access, **WorkManager** automatically synchronizes queued reports and optional S3 attachments to a 7-service serverless **AWS** backend (**API Gateway, Lambda, DynamoDB, S3, SNS, Cognito, CloudWatch**).

---

## Repository Structure

```
.
├── android/                  # Kotlin + Jetpack Compose + Material 3 Android App
│   ├── app/src/main/         # 15-screen UI, ViewModels, Repository, Room DB, Wi-Fi Direct, TCP, WorkManager
│   └── app/src/test/         # JVM unit tests (protocol, Room DB, repository, cloud sync)
├── cloud/                    # AWS Serverless Backend & Live Operations Dashboard
│   ├── template.yaml         # AWS SAM Infrastructure-as-Code
│   ├── src/sos_handler/      # Node.js 22 Lambda + DynamoDB + SNS + CloudWatch EMF metrics + tests
│   └── dashboard/            # Dark-navy Cloud Operations Dashboard connected to API Gateway
└── docs/
    ├── ARCHITECTURE.md       # System, Android, P2P, DB, AWS & Security Architecture + Mermaid diagrams
    ├── CONTRACT.md           # Versioned v1 NDJSON message protocol & lifecycle state machines
    ├── API.md                # HTTPS REST API contract
    ├── DEPLOYMENT.md         # Pre-deployment cost estimate, SAM deploy & teardown guide
    ├── TESTING.md            # Automated test suites & mandatory 2-phone offline physical test guide
    └── PRESENTATION.md       # Hackathon explanation & judge Q&A
```

---

## Key Features

- **Automatic BLE SOS Detection (Zero Manual Pairing):** Compact 18-byte non-PII BLE beacons (`0xFE99`) alert nearby ResQNet devices immediately with high-priority sound + vibration notifications, then initiate Wi-Fi Direct discovery/transfer.
- **100% Offline SOS & Multi-Hop A → B → C Relay:** Uses `WifiP2pManager` (`MeshController` + `ResQNetMeshService`) + persistent NDJSON TCP sockets on port `8888`, TTL/expiration bounds, and UUID deduplication.
- **Dual Independent Lifecycles (8 Tracked Milestones):**
  - Distinguishes: Saved locally, Emergency beacon broadcast, Emergency detected (BLE), Queued, Sent to peer, Delivered to peer (`HAVE`), Forwarded through relay, and Synchronized with AWS.
- **Unified Versioned Protocol (`v=1`):** Supports `SOS`, `ACK`, `HELLO`, and `HAVE` delta-inventory & receipt propagation.
- **Minimalist Light Purple-Blue UI:** Clean white (`#FFFFFF`) and light-grey (`#F6F7FB`) surfaces, purple-to-blue gradient accents (`#6366F1` → `#2563EB`), emergency red reserved exclusively for SOS/alerts, 4-tab bottom navigation (`Home`, `Nearby`, `History`, `Profile`), Location Verification screen (with Geocoder + accuracy radius), and Emergency Tracking visualization.
- **7-Service Serverless AWS Backend:** API Gateway, Lambda, DynamoDB, S3 (presigned photo attachments), SNS, Cognito (optional account auth), and CloudWatch, plus a live HTTPS Cloud Operations Dashboard.

---

## Quick Verification

### Cloud Unit Tests
```powershell
cd cloud\src\sos_handler
npm test
```

### Android Build & Unit Tests
```powershell
cd android
.\gradlew.bat testDebugUnitTest assembleDebug
```

See [docs/TESTING.md](docs/TESTING.md) for the mandatory two-phone offline physical demonstration steps and [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) for AWS deployment and cleanup.

