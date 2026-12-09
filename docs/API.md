# ResQNet — Cloud HTTPS API Specification (`v1`)

Base URL (set after SAM deployment): `https://<api-id>.execute-api.<region>.amazonaws.com/v1`

All endpoints require HTTPS (`TLS 1.2+`). Write and read operations use the `x-api-key` header (managed by Amazon API Gateway Usage Plan) except `/v1/health` which supports unauthenticated health verification.

---

## 1. Endpoints Overview

| Method | Path | Auth | Purpose |
|---|---|---|---|
| `GET` | `/v1/dashboard` | Open | Serves the Cloud Operations Dashboard HTML shell (data queries still require `x-api-key`) |
| `GET` | `/v1/health` | Open | Service health & DynamoDB/SNS configuration verification |
| `POST` | `/v1/sos` | `x-api-key` | Idempotent ingestion of offline `SOS` or `ACK` messages |
| `GET` | `/v1/sos` | `x-api-key` | List emergency reports (filterable by `cat`, `localStatus`, `limit`) |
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

### Request Body (`SOS`)
```json
{
  "v": 1,
  "id": "b7b6a0c4-4c6e-4f2d-9f31-18d9d7a64d12",
  "type": "SOS",
  "origin": "dev-a1b2c3d4",
  "name": "Citizen Phone A",
  "ts": 1765301405000,
  "ttl": 3,
  "prio": 5,
  "cat": "TRAPPED",
  "people": 4,
  "injured": 2,
  "text": "Water rising on 2nd floor near main gate.",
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
  "details": ["cat must be one of MEDICAL, TRAPPED, FIRE, SECURITY, SUPPLIES, OTHER"]
}
```

---

## 4. `GET /v1/sos`

Query parameters:
- `cat` (optional): Filter by emergency category (`MEDICAL`, `TRAPPED`, `FIRE`, `SECURITY`, `SUPPLIES`, `OTHER`).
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
    "SECURITY": 1,
    "SUPPLIES": 2,
    "OTHER": 0
  }
}
```
