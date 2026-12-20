# ResQNet — Versioned Message & API Contract (`v1`)

This contract defines the single canonical JSON schema shared across:
1. **Android Wi-Fi Direct TCP Transport** (newline-delimited JSON on port `8888`)
2. **Android Room Database Persistence**
3. **AWS API Gateway + Lambda + DynamoDB Backend**

---

## 1. Transport Framing (Offline TCP)

- **Protocol:** TCP over Wi-Fi Direct IPv4 (`ServerSocket` / `Socket` on port `8888`)
- **Framing:** Newline-Delimited JSON (**NDJSON**) — UTF-8 encoded single-line JSON object terminated by `\n` (`0x0A`).
- **Max Frame Size:** `65,536` bytes (`64 KB`). Lines exceeding this limit are rejected to prevent memory exhaustion.
- **Character Encoding:** UTF-8 without unescaped embedded newlines inside JSON strings.

---

## 2. Enumerations

### 2.1 `type` (Message Type)
| Value | Direction | Purpose |
|---|---|---|
| `"SOS"` | Citizen → Peers / Cloud | Emergency distress report |
| `"ACK"` | Responder → Peers / Cloud | Emergency acknowledgement or resolution |
| `"HELLO"` | Peer ↔ Peer | Link-level capability & device availability handshake |
| `"HAVE"` | Peer ↔ Peer | Inventory of known `SOS`/`ACK` message IDs for delta sync |
| `"CHAT_DIRECT"` | Peer ↔ Peer | End-to-end encrypted (`AES-256-GCM`) 1-to-1 message, location, or media reference |
| `"CHAT_GROUP"` | Peer ↔ Group | Multi-hop emergency group communication with UUID deduplication |
| `"SAFE_CHECKIN"` | Citizen → Peers / Cloud | `"I AM SAFE"` safety status broadcast to cancel unnecessary rescue alerts |
| `"HEARTBEAT"` | Disaster Mode Node → Peers | Periodic device availability, last-known GPS, and battery telemetry |
| `"MISSING_ALERT"` | Disaster Monitor → Peers / Cloud | Alert when a monitored node unexpectedly disappears beyond 150s (uses last-known GPS) |
| `"RESPONDER_CLAIM"` | Responder → Peers / Cloud | Rescue claim lock (`ASSIGNED` / `EN_ROUTE` / `ON_SCENE` / `COMPLETED`) to prevent duplicate dispatch |
| `"MEDIA_HEADER"` / `"MEDIA_CHUNK"` / `"MEDIA_ACK"` | Peer ↔ Peer | Resumable 24 KB chunked voice note (`.m4a`) and JPEG photograph transfers with SHA-256 integrity verification |

### 2.4 Notification Suppression Lifecycle
`RECEIVED` → `DELIVERED` → `ACKNOWLEDGED` → `READ` → `RESPONDER_ACK` → `RESOLVED`
- Tapping a notification or opening Emergency Details sets `READ` + `alertSilenced=true`, cancelling active vibration immediately and suppressing repeat alerts for the same SOS ID. Genuinely new SOS IDs ring/vibrate normally.

### 2.2 `cat` (Emergency Category — required for `SOS`)
| Value | Description | Base Severity Weight |
|---|---|---|
| `"MEDICAL"` | Injury, unconsciousness, medical trauma | 4 (High) |
| `"TRAPPED"` | Collapsed structure, flood entrapment, rescue needed | 5 (Critical) |
| `"FIRE"` | Active fire, smoke hazard, explosion risk | 4 (High) |
| `"ACCIDENT"` | Vehicle collision, structural collapse, serious accident | 4 (High) |
| `"SECURITY"` | Immediate physical threat, violence, hazardous site | 3 (Elevated) |
| `"SUPPLIES"` | Urgent water, food, shelter, power/insulin shortage | 2 (Moderate) |
| `"OTHER"` | General emergency needing assistance | 2 (Moderate) |

### 2.3 `ackStatus` (Acknowledgement Status — required for `ACK`)
| Value | Meaning |
|---|---|
| `"RESPONDER_ACK"` | A responder has received and acknowledged the SOS |
| `"RESOLVED"` | Emergency incident has been resolved / closed |

---

## 3. Canonical JSON Envelope

Every message uses the same versioned envelope (`v = 1`):

```json
{
  "v": 1,
  "id": "b7b6a0c4-4c6e-4f2d-9f31-18d9d7a64d12",
  "type": "SOS",
  "origin": "dev-a1b2c3d4",
  "name": "Zayn Citizen",
  "ts": 1765301400000,
  "ttl": 3,
  "prio": 5,
  "cat": "TRAPPED",
  "people": 4,
  "injured": 2,
  "text": "Water rising on 2nd floor near main gate, 2 injured.",
  "loc": {
    "lat": 24.8607,
    "lng": 67.0011,
    "acc": 12.5
  },
  "ref": null,
  "ackStatus": null,
  "haveIds": null
}
```

### Field Reference

| Field | Type | Required For | Constraints & Notes |
|---|---|---|---|
| `v` | `Int` | All | Must be `1` (reject unsupported future major versions or handle gracefully). |
| `id` | `String` | All | Globally unique UUID v4 string (max 64 chars). Used for deduplication & idempotency. |
| `type` | `String` | All | One of `SOS`, `ACK`, `HELLO`, `HAVE`. |
| `origin` | `String` | All | Stable local device installation ID (non-empty, max 64 chars). |
| `name` | `String?` | Optional | Human-readable device/sender label (max 64 chars). |
| `ts` | `Long` | All | Creation time in UTC epoch milliseconds (`> 0`). |
| `ttl` | `Int` | `SOS`, `ACK` | Remaining forwarding hops (`0..5`, default `3`). Decremented before relay; `0` stops forwarding. |
| `prio` | `Int` | `SOS` | Priority/severity (`1..5`, where `5` = Critical). Optional/ignored on `HELLO`/`HAVE`. |
| `cat` | `String?` | `SOS` | Required for `SOS`: `MEDICAL`, `TRAPPED`, `FIRE`, `SECURITY`, `SUPPLIES`, `OTHER`. |
| `people` | `Int?` | `SOS` | Affected people count (`1..10000`, default `1`). |
| `injured` | `Int?` | `SOS` | Injured people count (`0..10000`, `injured <= people` recommended, validated `>= 0`). |
| `text` | `String?` | `SOS` / Optional `ACK` | Emergency description or responder note (non-blank for `SOS`, max 1000 chars). |
| `loc` | `Location?` | Optional | `{ "lat": Double (-90..90), "lng": Double (-180..180), "acc": Float? }`. |
| `ref` | `String?` | `ACK` | Required for `ACK`: must match original `SOS.id`. |
| `ackStatus` | `String?` | `ACK` | Required for `ACK`: `RESPONDER_ACK` or `RESOLVED`. |
| `haveIds` | `List<String>?` | `HAVE` | Required for `HAVE`: up to 200 known `SOS`/`ACK` `id` values. |
| `expiresAt` | `Long?` | Optional | UTC epoch ms expiration (default `ts + 86400000` / 24h); expired messages are not relayed. |
| `relayPath` | `List<String>?` | Optional | Ordered hop chain (e.g. `["Phone A", "Phone B", "Phone C"]`, max 16 hops). |
| `reachedDevices` | `List<String>?` | Optional | Device labels confirming delivery receipt (`HAVE` / `ACK`). |
| `attachmentKey` | `String?` | Optional | Amazon S3 object key of optional photo attachment uploaded when online. |

---

## 4. Examples by Message Type

### 4.1 `HELLO`
```json
{"v":1,"id":"9d123e2a-1111-4444-8888-000000000001","type":"HELLO","origin":"dev-phone-b","name":"Responder Unit 1","ts":1765301401000,"ttl":0}
```

### 4.2 `HAVE`
```json
{"v":1,"id":"9d123e2a-1111-4444-8888-000000000002","type":"HAVE","origin":"dev-phone-b","name":"Responder Unit 1","ts":1765301402000,"ttl":0,"haveIds":["b7b6a0c4-4c6e-4f2d-9f31-18d9d7a64d12"]}
```

### 4.3 `SOS`
```json
{"v":1,"id":"b7b6a0c4-4c6e-4f2d-9f31-18d9d7a64d12","type":"SOS","origin":"dev-phone-a","name":"Citizen Phone A","ts":1765301405000,"ttl":3,"prio":5,"cat":"MEDICAL","people":2,"injured":1,"text":"Severe bleeding, trapped near west stairwell.","loc":{"lat":24.8607,"lng":67.0011,"acc":15.0}}
```

### 4.4 `ACK`
```json
{"v":1,"id":"c102f81b-2222-4a9c-9111-000000000099","type":"ACK","origin":"dev-phone-b","name":"Responder Unit 1","ts":1765301420000,"ttl":3,"ref":"b7b6a0c4-4c6e-4f2d-9f31-18d9d7a64d12","ackStatus":"RESPONDER_ACK","text":"Rescue team dispatched, stay on 2nd floor."}
```

---

## 5. Deterministic Priority & Severity Calculation

ResQNet uses a transparent, reproducible severity formula (`prio` `1..5`) so responders triage life-threatening emergencies first:

- Base score from category:
  - `TRAPPED`, `MEDICAL`: `4`
  - `FIRE`, `SECURITY`: `3`
  - `SUPPLIES`, `OTHER`: `2`
- Modifiers:
  - `+1` if `injured >= 1`
  - `+1` if `people >= 5`
- Clamped to `[1, 5]`.

---

## 6. Validation Rules

1. `v` must equal `1`. Backward-compatible unknown JSON fields are ignored during deserialization (`ignoreUnknownKeys = true`).
2. `id`, `origin`, and `type` must be non-blank strings.
3. `ts` must be positive (`> 0`).
4. `ttl` must be `>= 0` and `<= 6` (default `4`).
5. For `SOS`: `cat` must be valid enum, `people >= 1`, `injured >= 0`, `text` non-blank.
6. For `ACK`: `ref` must be non-blank and `ackStatus` must be `RESPONDER_ACK` or `RESOLVED`.
7. For `loc` (if present): `lat in -90.0..90.0`, `lng in -180.0..180.0`.
8. Duplicate `id` values are never re-inserted as new alerts and never re-forwarded.

---

## 7. Local & Cloud State Machines

### Local Delivery Lifecycle
`CREATED` → `QUEUED` → `SENDING` → `DELIVERED_TO_PEER` → `ACKNOWLEDGED` → `RESOLVED`

- `CREATED`: Saved locally in Room immediately on submit.
- `QUEUED`: Waiting locally when no peer TCP socket is currently active.
- `SENDING`: Written to at least one active peer TCP socket.
- `DELIVERED_TO_PEER`: Peer confirmed receipt (via `HAVE` inventory or inbound arrival).
- `ACKNOWLEDGED`: Valid `ACK` (`RESPONDER_ACK`) received/applied for `id`.
- `RESOLVED`: Valid `ACK` (`RESOLVED`) received/applied for `id`.

### Cloud Synchronization Lifecycle
`PENDING` → `SYNCING` → `SYNCED_TO_AWS` (or `FAILED` → `SYNCING` on retry)

---

## 8. Compact BLE Emergency Beacon Packet (`0xFE99`, 18 Bytes)

For initial no-pairing emergency alerting before Wi-Fi Direct establishes a TCP stream, `BleEmergencyBeaconCodec` packs a privacy-safe **18-byte** Service Data payload under 16-bit Service UUID `0xFE99` (total legacy BLE packet `29 bytes <= 31 bytes`):

| Offset | Length | Field | Description |
|---|---|---|---|
| `0..1` | 2B | Magic | ASCII `'R'`, `'Q'` (`0x52, 0x51`) |
| `2` | 1B | Version & Flags | `(version << 4) | (isEmergency ? 1 : 0) | (isRelayed ? 2 : 0)` |
| `3` | 1B | Category & Priority | `(categoryOrdinal << 4) | (priority & 0x0F)` |
| `4` | 1B | TTL | Remaining hop TTL (`0..6`) |
| `5..12` | 8B | Beacon Tag | First 8 bytes of `SHA-256(sosId)` (for duplicate alert suppression) |
| `13..14` | 2B | Sender Tag Hash | First 2 bytes of `SHA-256(originDeviceId)` (displayed as `RN-XXXX`) |
| `15..16` | 2B | Timestamp Bucket | `(createdAtMs / 60_000) & 0xFFFF` |
| `17` | 1B | Checksum | XOR checksum over bytes `0..16` |

- **Privacy Rule:** Names, phone numbers, descriptions, and GPS coordinates are **never** placed inside public BLE advertisements.
- **OS Limitation:** BLE notifications trigger without pairing while `ResQNetMeshService` runs; however, OS force-stop or aggressive OEM battery killing stops background BLE scanning, and stock Android may still show a system invitation dialog when Wi-Fi Direct forms its initial group.
