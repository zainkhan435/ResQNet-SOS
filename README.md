# ResQNet — Offline Emergency SOS Communication System

**ResQNet** is an offline-first emergency communication platform built for disaster scenarios (floods, earthquakes, fires, landslides, and cellular outages) where mobile networks and internet access are unavailable.

Citizens can broadcast structured, severity-scored **SOS alerts** directly to nearby Android responders over **Wi-Fi Direct (`WifiP2pManager`)** and **bidirectional TCP sockets (`Port 8888`)** with **zero internet, zero cellular signal, and zero Wi-Fi routers**. Responders can inspect incoming alerts, view coordinates, and send real-time **`ACK` (`RESPONDER_ACK` / `RESOLVED`)** confirmations back over the offline link. When any device regains internet access, **WorkManager** automatically synchronizes the local **Room** database queue to a serverless **AWS** backend (**API Gateway, Lambda, DynamoDB, SNS, CloudWatch**) with idempotent deduplication.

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

- **100% Offline SOS & Multi-Hop A → B → C Relay:** Uses `WifiP2pManager` (`MeshController` + `ResQNetMeshService`) + persistent NDJSON TCP sockets on port `8888`, optional BLE discovery radar (`BleDiscoveryManager`), TTL/expiration bounds, and UUID deduplication.
- **Dual Independent Lifecycles:**
  - Local Peer Delivery: `CREATED → QUEUED → SENDING → DELIVERED_TO_PEER → ACKNOWLEDGED → RESOLVED` (plus `forwardedThroughRelay`, `relayPath`, `reachedDevices`)
  - Cloud Sync: `PENDING → SYNCING → SYNCED_TO_AWS / FAILED`
- **Unified Versioned Protocol (`v=1`):** Supports `SOS`, `ACK`, `HELLO`, and `HAVE` delta-inventory & receipt propagation.
- **Clean White & Teal Healthcare UI:** Light background (`#F4F7F9`), crisp white cards, teal actions (`#0D9488`), red emergency SOS CTA, 4-tab bottom navigation (`Home`, `Nearby`, `History`, `Profile`), Location Confirmation screen, and Emergency Tracking screen.
- **7-Service Serverless AWS Backend:** API Gateway, Lambda, DynamoDB, S3 (optional encrypted attachments), SNS, Cognito (optional account auth), and CloudWatch, plus a live HTTPS Cloud Operations Dashboard.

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

