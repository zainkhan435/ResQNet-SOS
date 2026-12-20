# ResQNet — System Architecture

## 1. Overview & Problem Context

**ResQNet** (*Offline Emergency SOS Communication System*) enables citizens and emergency responders to exchange critical SOS alerts and acknowledgements between nearby Android devices **without mobile networks, internet access, or existing Wi-Fi routers**. Once any device regains internet connectivity, locally stored reports automatically synchronize to an AWS serverless backend for centralized persistence, responder visibility, alerting, and monitoring.

### Core Architectural Principle: Dual-Radio Offline + Hybrid Cloud Decoupling
- **BLE Zero-Pairing Alerting Layer:** Device A broadcasts a compact 18-byte non-PII BLE emergency beacon (`0xFE99`); Device B detects it automatically in foreground or background service (`ResQNetMeshService`), rings `RESQNET EMERGENCY ALERT`, and suppresses repeats/vibration permanently for that SOS ID once read (`READ`) or acknowledged (`RESPONDER_ACK`/`RESOLVED`).
- **Offline Data, Media & Encrypted Chat Plane (Zero Internet Dependency):** UI (**Flutter Add-to-App UI** + Platform Channel bridge + **Preserved Compose Screens**) → ViewModel → Repository → Room Database v5 + `PriorityPacketScheduler` (`SOS` P5..P1 > `MISSING_ALERT` > `ACK`/`RESPONDER_CLAIM` > `SAFE_CHECKIN` > `CHAT_DIRECT`/`CHAT_GROUP` > `MEDIA_*`) + Wi-Fi Direct (`WifiP2pManager`) + NDJSON TCP Sockets (`Port 8888`) with resumable 24 KB chunking & SHA-256 verification.
- **Disaster Mode & Missing Device Monitoring:** Periodic heartbeats track battery %, reachability (`ONLINE` / `OUT_OF_RANGE` / `MISSING_ALERT` after 150s), and last-known GPS (honestly documenting that powered-off phones cannot transmit live GPS).
- **Cloud Plane (Java 21 Spring Boot + Preserved 7 AWS Services):** `backend-java/` modular Spring Boot 3.4 backend (Auth/Cognito, Users/Emergency Card, SOS, Messaging, Media/S3 presign, Location/Heartbeats, SNS Notification, Sync, Responder claim lock, CloudWatch EMF metrics, Hybrid Gemini/OpenAI AI with offline safety fallback) alongside the live `ap-south-1` AWS SAM serverless deployment (`resqnet-cloud`).

Neither plane blocks the other. An offline SOS is immediately persisted locally and transmitted over Wi-Fi Direct even in Airplane Mode (with Wi-Fi enabled).

---

## 2. High-Level System Architecture

```mermaid
flowchart TD
    subgraph Android["Android Application (Citizen & Responder Modes)"]
        UI["Jetpack Compose Material 3 UI (15 Screens)"]
        VM["ViewModels (StateFlow / SharedFlow)"]
        REPO["ResQNetRepository (Single Source of Truth)"]
        DB["Room Database (SQLite: SOS, ACK, Sync State)"]
        SVC["ResQNetMeshService (Foreground Service)"]
        WFD["WifiP2pManager + BroadcastReceiver"]
        TCP["TCP Transport (Port 8888, NDJSON, Bidirectional)"]
        WM["WorkManager (CloudSyncWorker + Connectivity Trigger)"]

        UI <--> VM
        VM <--> REPO
        REPO <--> DB
        REPO <--> SVC
        SVC <--> WFD
        SVC <--> TCP
        DB <--> WM
        REPO <--> WM
    end

    subgraph Peer["Nearby Android Device (ResQNet Peer)"]
        P_TCP["TCP Socket (Port 8888)"]
        P_WFD["Wi-Fi Direct Peer"]
        P_WFD <--> P_TCP
    end

    WFD <-- "802.11 P2P Group (GO 192.168.49.1)" --> P_WFD
    TCP <-- "NDJSON over Persistent TCP" --> P_TCP

    subgraph AWS["AWS Cloud Infrastructure (Serverless)"]
        APIGW["Amazon API Gateway (HTTPS REST API + API Key)"]
        LAMBDA["AWS Lambda (Validate, Idempotent Write, Query, Notify)"]
        DDB["Amazon DynamoDB (ResQNetReports Table + Status/Time GSIs)"]
        SNS["Amazon SNS (Emergency Alerts Topic - Verified Test Subscribers)"]
        CW["Amazon CloudWatch (Logs, Custom Metrics, Error Alarms)"]
        DASH["Cloud Operations Dashboard (Static Web App + Live API)"]

        WM -- "HTTPS POST /sos" --> APIGW
        DASH -- "HTTPS GET /sos & GET /stats" --> APIGW
        APIGW --> LAMBDA
        LAMBDA --> DDB
        LAMBDA --> SNS
        LAMBDA --> CW
    end
```

---

## 3. Technology Selection & Rationale

| Layer | Technology | Why Selected |
|---|---|---|
| **Language** | Kotlin 2.0 + Coroutines + Flow | Structured concurrency prevents main-thread blocking on sockets/DB; reactive `StateFlow` drives Compose UI automatically. |
| **UI Framework** | Jetpack Compose + Material 3 | Minimalist white/light-grey healthcare UI with purple-blue gradients (`#6366F1` → `#2563EB`), exclusive emergency red for SOS/alerts, and 4-tab navigation. |
| **Local Persistence** | Room Database v4 (SQLite) | Compile-time verified SQL, schema migrations (`1->2->3->4`), reactive `Flow` queries, UUID deduplication, and 8-milestone tracking (`beaconBroadcasted`, `detectedViaBle`). |
| **Zero-Pairing Alerts** | Android BLE (`0xFE99`) | Compact 18-byte Service Data beacon broadcasts SOS alerts & triggers instant sound/vibration notifications without prior Wi-Fi/BT pairing. |
| **Offline Discovery & Relay** | Android Wi-Fi Direct (`WifiP2pManager`) | Peer-to-peer Wi-Fi without router or cellular signal; supports Device A → Device B → Device C relay within TTL/expiration bounds. |
| **Offline Transport** | Persistent Bidirectional TCP (`Port 8888`, NDJSON) | Reliable ordered delivery over P2P IP link (`192.168.49.1`) with `HAVE` delta sync & retry queue. |
| **Background Execution** | Android Foreground Service (`connectedDevice`) | Sustains filtered BLE emergency monitoring and Wi-Fi Direct sockets with screen off (subject to OS force-stop / battery optimization). |
| **Cloud Sync** | `WorkManager` (`NetworkType.CONNECTED` + Exponential Backoff) | OS-guaranteed execution when internet returns, uploading JSON reports and optional S3 photos. |
| **Cloud API & Auth** | Amazon API Gateway + Amazon Cognito | Managed TLS/HTTPS termination, API key Usage Plan, and optional Cognito responder sign-in. |
| **Cloud Compute** | AWS Lambda (Node.js 22.x) | Zero idle cost, schema validation, idempotency, and presigned S3 upload/download generation. |
| **Cloud Storage & Media** | Amazon DynamoDB + Amazon S3 | DynamoDB conditional `attribute_not_exists(id)` deduplication + S3 scene attachment bucket (30-day expiry). |
| **Notifications** | Amazon SNS | Decoupled fan-out to verified email/SMS test subscribers without coupling Lambda to notification delivery retries. |
| **Observability** | Amazon CloudWatch | Structured JSON logs, custom ingestion/error metrics, and alarms for API 5xx / Lambda errors. |

---

## 4. Android Application Architecture (MVVM + Clean Repository)

```mermaid
flowchart LR
    Screens["Compose Screens (Zero DB/Socket Logic)"] --> VMs["ViewModels (UI State & Actions)"]
    VMs --> Repo["ResQNetRepository"]
    Repo --> Dao["Room DAOs (LocalSosDao, PeerEventDao)"]
    Repo --> Mesh["MeshTransportController (Service Binding / Flow)"]
    Repo --> Sync["CloudSyncScheduler (WorkManager)"]
```

### Package Layout (`com.resqnet.app`)
- `domain/model/`: Protocol models (`ProtocolMessage`, `SosCategory`, `MessageType`, `AckStatus`, `LocalMessageStatus`, `CloudSyncStatus`, `SeverityCalculator`).
- `data/local/`: Room `ResQNetDatabase`, `SosEntity`, `PeerLogEntity`, `SosDao`, `Converters`, `DatabaseMigrations`, `UserPreferences` (DataStore / SharedPreferences).
- `data/network/`:
  - `WifiDirectManager`: `WifiP2pManager` wrapper, `BroadcastReceiver`, Android 13+ runtime permission helpers, peer list & connection info `StateFlow`s.
  - `TcpTransportEngine`: `ServerSocket(8888)` (for Group Owner) + `Socket` client (for Group Client) with automatic backoff retry, per-socket reader/writer coroutines, NDJSON parser/serializer, heartbeat/HELLO, HAVE delta sync, and controlled TTL forwarding.
  - `ResQNetMeshService`: Foreground service hosting `WifiDirectManager` + `TcpTransportEngine` and forwarding events to `ResQNetRepository`.
- `data/remote/`: `CloudApiClient` (HTTPS `HttpURLConnection`/OkHttp), `CloudSyncWorker` (`CoroutineWorker`).
- `data/repository/`: `ResQNetRepository` — unifies local DB writes, deduplication, P2P forwarding, ACK processing, and WorkManager enqueueing.
- `ui/theme/`: Dark navy emergency color palette, typography, shapes.
- `ui/components/`: Reusable SOS cards, severity badges, status pills, connection banners, empty states.
- `ui/screens/`: All 15 screens cleanly decoupled via ViewModels and Jetpack Navigation Compose.

---

## 5. Offline Networking & Wi-Fi Direct Topology

### Overcoming the Wi-Fi Direct IP Asymmetry
In Android Wi-Fi Direct (`WifiP2pManager`):
1. When two devices connect, Android negotiates one **Group Owner (GO)** and one or more **Group Clients (GC)**.
2. `WifiP2pInfo` gives **both** devices `groupOwnerAddress` (`192.168.49.1`), **not** the client's IP!
3. **Solution:**
   - **Group Owner** always starts `ServerSocket(8888)` (`SO_REUSEADDR = true`) and accepts incoming TCP connections from all Group Clients.
   - **Group Client** always opens a persistent TCP `Socket` to `groupOwnerAddress:8888` with exponential retry (handling the startup window before GO's `ServerSocket` binds).
   - Once connected, each TCP connection spawns dedicated **reader** and **writer** loops over NDJSON. Because TCP is full-duplex, **both Citizen and Responder can send SOS and ACK regardless of which phone became GO or GC!**

### Handshake & Controlled Forwarding
```mermaid
sequenceDiagram
    participant A as Phone A (Citizen)
    participant B as Phone B (Responder)

    Note over A,B: Wi-Fi Direct Group Formed (GO = 192.168.49.1)
    A->>B: TCP Connect (Port 8888)
    A->>B: HELLO {origin, name, ts}
    B->>A: HELLO {origin, name, ts}
    A->>B: HAVE {haveIds: [...]}
    B->>A: HAVE {haveIds: [...]}
    Note over A: Citizen creates SOS (QUEUED)
    A->>B: SOS {v:1, id, cat, prio, people, injured, text, loc, ttl:3}
    Note over A: Local status -> SENT
    B-->>A: Delivery / HAVE confirmation or ACK
    Note over B: Responder taps Acknowledge
    B->>A: ACK {v:1, id, ref: sosId, ackStatus: RESPONDER_ACK}
    Note over A,B: SOS status -> ACKNOWLEDGED
```

### Controlled Multi-Hop Forwarding & Honest Limitations
- **Wi-Fi Direct Limitation:** Standard Android `WifiP2pManager` supports star topology within a single P2P group (1 GO + multiple GCs), not simultaneous multi-group ad-hoc Wi-Fi meshing on stock unrooted hardware.
- **Controlled Forwarding Within/Across Sessions:** Every `SOS` and `ACK` carries a unique `id`, `origin`, and `ttl` (default `3`). Every node maintains a persistent Room `seen` set (`id` primary key). Incoming messages with known `id` or `ttl <= 0` are **never** re-forwarded. Newly forwarded messages decrement `ttl = ttl - 1` and exclude the ingress socket, preventing routing loops and duplicate storms when a device bridges sessions sequentially or relays across multiple connected group clients.

---

## 6. Database & Lifecycle Separation

ResQNet tracks two **strictly independent** lifecycles per emergency report in Room (`sos_reports` table):

1. **Local Mesh Delivery Lifecycle (`localStatus`):**
   `QUEUED` → `SENT` → `DELIVERED` → `ACKNOWLEDGED` → `RESOLVED`
   - Never moves backwards (monotonic state progression enforced in Repository/DAO).
2. **Cloud Synchronization Lifecycle (`cloudStatus`):**
   `PENDING` → `SYNCING` → `SYNCED` (or `FAILED` → retried back to `SYNCING`)

Separating these lifecycles guarantees that an emergency acknowledged offline (`ACKNOWLEDGED`) still accurately shows `PENDING` for AWS sync until uploaded, and an offline sync failure (`FAILED`) never obscures local P2P delivery status.

---

## 7. AWS Serverless Cloud Architecture & Security

### Data Flow
1. **Submission (`POST /v1/sos`):** Authenticated by `x-api-key` (or Cognito/IAM if extended), validated strictly against protocol `v=1` schema, written to DynamoDB `ResQNetReports` using `ConditionExpression: attribute_not_exists(id)` for idempotency.
2. **Acknowledgment Sync (`PATCH /v1/sos/{id}/ack` or `POST /v1/sos` upsert on ACK):** Updates/records `RESPONDER_ACK` or `RESOLVED` state safely with timestamp ordering.
3. **Retrieval (`GET /v1/sos`, `GET /v1/stats`):** Returns paginated/filtered emergency reports and aggregated category/status counts for authorized Responder devices and the Cloud Operations Dashboard.
4. **Notification (Amazon SNS):** On *new* critical or high-severity SOS ingestion (`isNew == true`), Lambda publishes a sanitized summary (avoiding unnecessary PII exposure, including approximate coordinates and severity) to an SNS Topic (`ResQNetEmergencyAlerts`) subscribed only to **verified developer/responder test endpoints**.
5. **Monitoring (Amazon CloudWatch):** Every Lambda invocation emits structured JSON logs plus embedded CloudWatch metrics (`SosIngested`, `SosDuplicate`, `ValidationErrors`, `SnsPublished`). CloudWatch Alarms monitor Lambda errors and API Gateway 5XX responses.

### Security Controls
- **No hardcoded secrets:** API URL and API key live in local untracked configuration (`local.properties` / encrypted/private app preferences) and AWS Secrets/API Gateway Usage Plans.
- **Least-privilege IAM:** Lambda execution role grants only `dynamodb:PutItem`, `dynamodb:GetItem`, `dynamodb:UpdateItem`, `dynamodb:Scan`/`Query` on the single `ResQNetReports` table and indexes, `sns:Publish` on the single alert topic, and CloudWatch log stream permissions.
- **Public DB protection:** DynamoDB has zero direct internet exposure; all access flows through API Gateway + Lambda validation.
- **Input sanitization & bounds:** Max payload sizes, coordinate bounds (`[-90, 90]`, `[-180, 180]`), strict enum checks, and NDJSON line-length limits protect both Android sockets and AWS Lambda.

---

## 8. Error-Handling Strategy

| Failure Scenario | Handling Strategy |
|---|---|
| **Wi-Fi disabled / permissions denied** | UI guides user with exact Android 13+ vs <13 rationale; P2P manager stays idle safely without crashing. |
| **Socket disconnect / GO restarts** | Exponential reconnect on GC; TCP reader closes cleanly on EOF; `QUEUED` and `PENDING` messages remain safe in Room and re-sync via `HAVE` upon reconnect. |
| **Malformed NDJSON packet** | Logged and dropped per-line; connection remains protected against partial reads (`BufferedReader.readLine()`) and oversized lines. |
| **Duplicate message arrival** | Room `PRIMARY KEY(id)` + in-memory LRU cache suppresses duplicate UI alerts and re-forwarding. |
| **No internet / AWS timeout** | `CloudSyncWorker` marks attempt `FAILED` with error reason + retry count and reschedules via WorkManager exponential backoff (`NetworkType.CONNECTED`). |
| **Duplicate AWS upload retry** | Lambda DynamoDB conditional write returns `200 OK` (`status: "DUPLICATE_IGNORED"`) so Android safely transitions `cloudStatus` → `SYNCED`. |
