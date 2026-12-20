# ResQNet — Cloud HTTPS API Specification (`v1`)

Base URL (live deployed `ap-south-1` endpoint): `https://83wpayr2oi.execute-api.ap-south-1.amazonaws.com/v1`

All endpoints require HTTPS (`TLS 1.2+`). Write and read operations use the `x-api-key` header (managed by Amazon API Gateway Usage Plan) and optionally `Authorization: Bearer <CognitoIdToken>`, except `/v1/health`, `/v1/config`, and `/v1/dashboard` which are public.

---

## 1. Endpoints Overview

| Method | Path | Auth | Purpose |
|---|---|---|---|
| `GET` | `/v1/dashboard` | Open | Serves the Cloud Operations Dashboard HTML shell (data queries still require `x-api-key`) |
| `GET` | `/v1/health` | Open | Service health & DynamoDB/SNS configuration verification |
| `GET` | `/v1/config` | Open | Runtime AWS region, Cognito User Pool/Client IDs, and S3 attachment capability |
| `POST` | `/v1/attachments/presign` | `x-api-key` | Generate a 5-minute presigned S3 `PUT` URL + `objectKey` for an optional attachment |
| `GET` | `/v1/attachments/presign` | `x-api-key` | Generate a 15-minute presigned S3 `GET` URL for viewing a stored `attachments/...` key |
| `POST` | `/v1/sos` | `x-api-key` | Idempotent ingestion of offline `SOS` or `ACK` messages (and relay path merge) |
| `GET` | `/v1/sos` | `x-api-key` | List emergency reports (filterable by `cat`, `ackStatus`, `limit`) |
| `GET` | `/v1/sos/{id}` | `x-api-key` | Retrieve a single report by `id` |
| `GET` | `/v1/stats` | `x-api-key` | Aggregated counts by category, status, affected, and injured people |

---

## 2. `GET /v1/health`

### Response `200 OK`
```json
{
  "ok": true,
  "service": "resqnet-cloud",
  "protocolVersion": 1,
  "timestamp": "2026-12-09T18:45:00.000Z"
}
```

---

## 3. `POST /v1/sos`

Ingests either a canonical `SOS` report or an `ACK` update using the exact envelope defined in [CONTRACT.md](./CONTRACT.md).

### Request Headers
- `Content-Type: application/json`
- `x-api-key: <API_GATEWAY_KEY>`
- `Authorization: Bearer <CognitoIdToken>` *(optional; verified user identity logged alongside submission)*

### Request Body (`SOS`)
```json
{
  "v": 1,
  "id": "b7b6a0c4-4c6e-4f2d-9f31-18d9d7a64d12",
  "type": "SOS",
  "origin": "dev-a1b2c3d4",
  "name": "Citizen Phone A",
  "ts": 1765301405000,
  "ttl": 4,
  "expiresAt": 1765387805000,
  "prio": 5,
  "cat": "TRAPPED",
  "people": 4,
  "injured": 2,
  "text": "Water rising on 2nd floor near main gate.",
  "relayPath": ["Citizen Phone A", "Relay Phone B"],
  "attachmentKey": "attachments/b7b6a0c4-4c6e-4f2d-9f31-18d9d7a64d12-1765301499.jpg",
  "loc": {
    "lat": 24.8607,
    "lng": 67.0011,
    "acc": 12.5
  }
}
```

### Responses
- **`201 Created`** (New SOS stored in DynamoDB; SNS alert published if configured)
```json
{
  "ok": true,
  "status": "CREATED",
  "id": "b7b6a0c4-4c6e-4f2d-9f31-18d9d7a64d12",
  "snsPublished": true
}
```
- **`200 OK`** (Duplicate `id` already present in DynamoDB — idempotent retry safe)
```json
{
  "ok": true,
  "status": "DUPLICATE_IGNORED",
  "id": "b7b6a0c4-4c6e-4f2d-9f31-18d9d7a64d12",
  "snsPublished": false
}
```
- **`200 OK`** (When `type: "ACK"` references an existing SOS `ref` ID)
```json
{
  "ok": true,
  "status": "ACK_APPLIED",
  "id": "c102f81b-2222-4a9c-9111-000000000099",
  "ref": "b7b6a0c4-4c6e-4f2d-9f31-18d9d7a64d12",
  "ackStatus": "RESPONDER_ACK"
}
```
- **`400 Bad Request`** (Invalid version, missing fields, out-of-range coordinates, invalid category)
```json
{
  "ok": false,
  "error": "VALIDATION_ERROR",
  "details": ["cat must be one of MEDICAL, TRAPPED, FIRE, ACCIDENT, SECURITY, SUPPLIES, OTHER"]
}
```

---

## 4. `GET /v1/sos`

Query parameters:
- `cat` (optional): Filter by emergency category (`MEDICAL`, `TRAPPED`, `FIRE`, `ACCIDENT`, `SECURITY`, `SUPPLIES`, `OTHER`).
- `ackStatus` (optional): Filter by `NONE`, `RESPONDER_ACK`, or `RESOLVED`.
- `limit` (optional): `1..200` (default `50`).

### Response `200 OK`
```json
{
  "ok": true,
  "count": 1,
  "items": [
    {
      "id": "b7b6a0c4-4c6e-4f2d-9f31-18d9d7a64d12",
      "v": 1,
      "type": "SOS",
      "origin": "dev-a1b2c3d4",
      "name": "Citizen Phone A",
      "ts": 1765301405000,
      "prio": 5,
      "cat": "TRAPPED",
      "people": 4,
      "injured": 2,
      "text": "Water rising on 2nd floor near main gate.",
      "loc": { "lat": 24.8607, "lng": 67.0011, "acc": 12.5 },
      "ackStatus": "NONE",
      "syncedAt": "2026-12-09T18:45:10.123Z"
    }
  ]
}
```

---

## 5. `GET /v1/stats`

### Response `200 OK`
```json
{
  "ok": true,
  "totalReports": 12,
  "activeUnacked": 5,
  "acknowledged": 4,
  "resolved": 3,
  "totalAffectedPeople": 34,
  "totalInjuredPeople": 7,
  "byCategory": {
    "MEDICAL": 3,
    "TRAPPED": 4,
    "FIRE": 2,
    "ACCIDENT": 2,
    "SECURITY": 1,
    "SUPPLIES": 2,
    "OTHER": 0
  }
}
```

---

## 6. `GET /v1/config`

Returns runtime Cognito User Pool configuration and S3 attachment support.

### Response `200 OK`
```json
{
  "ok": true,
  "region": "ap-south-1",
  "cognitoUserPoolId": "ap-south-1_666XcIxUW",
  "cognitoClientId": "6uusj154j480t04qr20lgsl7it",
  "attachmentsEnabled": true
}
```

---

## 7. `POST /v1/attachments/presign` & `GET /v1/attachments/presign`

Generates short-lived Amazon S3 presigned URLs so the Android app can upload an optional SOS photo attachment when online without embedding IAM credentials.

### `POST /v1/attachments/presign`
Request body: `{ "sosId": "b7b6a0c4...", "contentType": "image/jpeg" }`  
Response `200 OK`: `{ "ok": true, "objectKey": "attachments/b7b6a0c4...-1765301499.jpg", "uploadUrl": "https://...", "expiresInSeconds": 300 }`

### `GET /v1/attachments/presign?key=attachments/...`
Response `200 OK`: `{ "ok": true, "objectKey": "attachments/...", "downloadUrl": "https://...", "expiresInSeconds": 900 }`

---

## 8. Java Spring Boot Backend Extended Endpoints (`backend-java/`)

When deployed or run via Spring Boot (`port 8080`, Servlet stack with AWS SDK v2), ResQNet preserves every `/v1/*` contract above and adds:

| Method | Path | Auth | Purpose |
|---|---|---|---|
| `POST` / `GET` | `/v1/chat/messages` | `x-api-key` / Cognito | Sync and query 1-to-1 and emergency group messages (`conversationId`, `groupId`) |
| `POST` / `GET` | `/v1/checkin` | `x-api-key` / Cognito | Record and query `"I AM SAFE"` emergency check-ins |
| `POST` / `GET` | `/v1/heartbeats` | `x-api-key` / Cognito | Track Disaster Mode device reachability (`ONLINE`, `OUT_OF_RANGE`, `MISSING_ALERT`) + trigger SNS missing-device alert |
| `GET` | `/v1/map/zones` | `x-api-key` / Cognito | Reference shelters, hospitals, and safe zones for offline map caching |
| `POST` | `/v1/responder/claim` | `x-api-key` / Cognito | Atomic responder assignment lock (returns `409 Conflict` to prevent duplicate rescue dispatches) |
| `POST` / `GET` | `/v1/users/profile`, `/v1/users/emergency-card` | `x-api-key` / Cognito | Profile & consent-gated medical Emergency Card backup |
| `POST` | `/v1/sync/batch` | `x-api-key` / Cognito | Combined offline-to-cloud batch synchronization of SOS, ACK, chats, and heartbeats |
| `POST` / `GET` | `/v1/ai/assist`, `/v1/ai/capabilities` | `x-api-key` / Cognito | Hybrid Gemini + OpenAI assistant with verified offline emergency safety fallback (keys backend-only) |
| `GET` | `/actuator/health`, `/actuator/metrics` | Open / Authorized | Spring Boot Actuator observability endpoints |
