# ResQNet — Offline Emergency SOS Communication System

**ResQNet** is an offline-first emergency communication platform built for disaster scenarios (floods, earthquakes, fires, landslides, and cellular outages) where mobile networks and internet access are unavailable.

Citizens trigger structured, severity-scored **SOS alerts** with **automatic BLE emergency beacon broadcasting** (`0xFE99`), alerting nearby ResQNet devices immediately via high-priority notification without requiring manual Bluetooth pairing or opening Nearby Devices first. Full SOS messages and **`ACK` (`RESPONDER_ACK` / `RESOLVED`)** updates transfer over **Wi-Fi Direct (`WifiP2pManager`)** and **bidirectional TCP sockets (`Port 8888`)** across **Device A → Device B → Device C** hops with **zero internet, zero cellular signal, and zero Wi-Fi routers**. When any device regains internet access, **WorkManager** automatically synchronizes queued reports and optional S3 attachments to a 7-service serverless **AWS** backend (**API Gateway, Lambda, DynamoDB, S3, SNS, Cognito, CloudWatch**).

---

## Repository Structure

```
.
├── android/                  # Kotlin Native Core (BLE, Wi-Fi Direct, TCP 8888, Room v5, WorkManager, Security)
│   ├── app/src/main/         # Preserved Compose diagnostics/UI + FlutterEngine Add-to-App bridge
│   └── app/src/test/         # JVM & Robolectric unit/migration/relay/crypto tests
├── flutter_ui/               # Modern Flutter Material 3 UI Module (Home, Connect/Chat, Offline Map, Triage, Profile/AI)
│   ├── lib/                  # Screens, Offline OSM tactical map, Voice/Photo chat, EN/HI/KN/TA/TE/ML L10n
│   └── test/                 # Flutter widget & multilingual tests
├── backend-java/             # Primary Java 21 Spring Boot 3.4 Backend (Maven, JPA, Security, Actuator, AWS SDK v2)
│   ├── src/main/java/        # Modular services: SOS, Users, Messaging, Media/S3, Location, SNS, Responder, Sync, Gemini/OpenAI AI
│   └── src/test/java/        # MockMvc Spring Boot integration tests
├── cloud/                    # Existing AWS SAM Serverless Infrastructure & Live Web Dashboard (PRESERVED)
│   ├── template.yaml         # API Gateway, Lambda, DynamoDB, S3, Cognito, SNS, CloudWatch
│   ├── src/sos_handler/      # Node.js 22 Lambda + EMF metrics + tests
│   └── dashboard/            # Cloud Operations Web Dashboard
└── docs/
    ├── ARCHITECTURE.md       # Complete Platform Architecture (Kotlin + Flutter + Spring Boot + AWS)
    ├── CONTRACT.md           # Versioned v1 NDJSON message protocol, media chunking & lifecycles
    ├── API.md                # AWS + Spring Boot HTTPS REST API contract
    ├── DEPLOYMENT.md         # Deployment & AWS cost guide
    ├── TESTING.md            # Automated & multi-phone physical verification steps
    └── PRESENTATION.md       # Demonstration & architecture overview
```

---

## Quick Verification

### Java Spring Boot Backend Tests
```powershell
mvn -f backend-java\pom.xml test
```

### Flutter UI & Localization Tests
```powershell
cd flutter_ui
flutter test
```

### Cloud Unit Tests
```powershell
cd cloud\src\sos_handler
npm test
```

### Android Build & Unit Tests
```powershell
cd flutter_ui
flutter pub get
cd ..\android
.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease
```

See [docs/TESTING.md](docs/TESTING.md) for the mandatory two-phone offline physical demonstration steps and [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) for AWS deployment and cleanup.

