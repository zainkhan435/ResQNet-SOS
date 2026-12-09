# ResQNet Cloud Backend & Operations Dashboard

Serverless AWS backend and live operations dashboard for **ResQNet**.

## Architecture

```
Android WorkManager / Ops Dashboard
        │  HTTPS (x-api-key)
        ▼
Amazon API Gateway (REST API v1 + Usage Plan)
        │
        ▼
AWS Lambda (Node.js 22.x — Validation, Idempotency, Stats, Notifications)
   ├──▶ Amazon DynamoDB (ResQNetReports — PK: id, GSI: ByTypeTsIndex)
   ├──▶ Amazon SNS (ResQNetEmergencyAlerts — Optional verified test email)
   └──▶ Amazon CloudWatch (Structured JSON Logs, EMF Custom Metrics, Alarms, Dashboard)
```

## Components

- `template.yaml` — Complete AWS SAM Infrastructure-as-Code template.
- `src/sos_handler/` — Lambda handler, strict `v1` protocol validator (matching `docs/CONTRACT.md`), DynamoDB repository, SNS publisher, and comprehensive unit tests (`node --test`).
- `dashboard/` — Responsive dark-navy Cloud Operations Dashboard connecting directly to the deployed API Gateway endpoint.

## Quick Local Build & Tests

```bash
cd cloud/src/sos_handler
npm run build
npm test
```

## Deployment & Cost Summary

See [docs/DEPLOYMENT.md](../docs/DEPLOYMENT.md) for pre-deployment cost estimates, AWS CLI / SAM deployment commands, verification tests, and full stack cleanup (`sam delete`).
