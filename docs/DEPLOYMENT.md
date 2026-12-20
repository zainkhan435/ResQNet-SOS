# ResQNet — Deployment & Cost Guide

## 1. Estimated AWS Cost Before Deployment

ResQNet uses strictly **serverless, pay-per-use AWS services** with no always-on EC2 instances, NAT Gateways, or RDS databases.

| AWS Service | Configuration | Idle Monthly Cost | Hackathon / Demo Cost (1,000–5,000 requests) |
|---|---|---|---|
| **Amazon API Gateway** | Regional REST API + Usage Plan | $0.00 | ~$0.00–$0.02 (Free Tier: 1M API calls/mo for 12 mos, otherwise $3.50/1M) |
| **AWS Lambda** | Node.js 22.x, ARM64, 256 MB | $0.00 | $0.00 (Free Tier: 1M requests + 400,000 GB-sec/mo permanently) |
| **Amazon DynamoDB** | On-Demand (`PAY_PER_REQUEST`), 1 GSI | $0.00 | ~$0.00–$0.01 (Free Tier: 25 GB storage + 25 WCU/RCU equivalent) |
| **Amazon SNS** | Email / internal topic alerts | $0.00 | $0.00 (First 1,000 email notifications/mo free) |
| **Amazon CloudWatch** | 14-day log retention, 2 alarms, 1 dashboard | $0.00–$0.20 | ~$0.00–$3.20 (Free Tier covers 5 GB logs, 10 alarms, 3 dashboards) |

**Estimated total monthly cost for low/demo traffic:** **$0.00 – $0.25/month** (and **$0.00** within AWS Free Tier).

---

## 2. Prerequisites

1. AWS CLI v2 (`aws --version`)
2. AWS SAM CLI (`sam --version`)
3. Node.js 20+ (`node --version`)
4. Configured IAM credentials (`aws sts get-caller-identity`)

---

## 3. Deploy AWS Backend (SAM)

```powershell
cd cloud
sam validate --lint
sam build
sam deploy --guided --stack-name resqnet-cloud --capabilities CAPABILITY_IAM CAPABILITY_AUTO_EXPAND
```

Optional parameter for verified email alert testing:
```powershell
sam deploy --stack-name resqnet-cloud --capabilities CAPABILITY_IAM --parameter-overrides AlertEmail=your-verified-test@example.com
```
*(After deployment, check your inbox and click "Confirm subscription" on the AWS SNS confirmation email.)*

---

## 4. Retrieve Deployed Endpoint & API Key

```powershell
# Get API Base URL and Key ID
aws cloudformation describe-stacks --stack-name resqnet-cloud --query "Stacks[0].Outputs"

# Retrieve the generated API Key secret value (never commit this!)
aws apigateway get-api-key --api-key <ApiKeyId> --include-value --query "value" --output text
```

---

## 5. Configure Android App & Dashboard

### Android (`android/local.properties` — gitignored)
```properties
RESQNET_API_BASE_URL=https://<api-id>.execute-api.<region>.amazonaws.com/v1
RESQNET_API_KEY=<api-key-value>
```
You can also update or inspect the endpoint dynamically in the ResQNet app under **Settings → Cloud Sync Endpoint**.

### Cloud Operations Dashboard (`cloud/dashboard/index.html`)
Open `cloud/dashboard/index.html` in a browser (or host statically via S3/CloudFront if desired), paste the `ApiBaseUrl` and `x-api-key`, and click **Connect & Fetch Live AWS**.

---

## 6. Post-Deployment Smoke Verification

```powershell
# 1. Health check (open)
curl https://<api-id>.execute-api.<region>.amazonaws.com/v1/health

# 2. Submit test SOS
curl -X POST https://<api-id>.execute-api.<region>.amazonaws.com/v1/sos `
  -H "Content-Type: application/json" `
  -H "x-api-key: <api-key>" `
  -d '{"v":1,"id":"smoke-test-001","type":"SOS","origin":"cli-smoke","name":"CLI Test","ts":1765301400000,"ttl":3,"cat":"MEDICAL","people":2,"injured":1,"text":"Smoke test report","loc":{"lat":24.8607,"lng":67.0011}}'

# 3. Verify deduplication (same id returns DUPLICATE_IGNORED, HTTP 200)
# Repeat POST above and confirm status == DUPLICATE_IGNORED

# 4. Query reports & stats
curl -H "x-api-key: <api-key>" https://<api-id>.execute-api.<region>.amazonaws.com/v1/sos
curl -H "x-api-key: <api-key>" https://<api-id>.execute-api.<region>.amazonaws.com/v1/stats
```

---

## 7. Cleanup / Teardown Commands

To delete every AWS resource created by ResQNet and guarantee zero ongoing charges:

```powershell
sam delete --stack-name resqnet-cloud --no-prompts
```

Confirm stack removal:
```powershell
aws cloudformation describe-stacks --stack-name resqnet-cloud
```

---

## 8. Live Deployed Environment (Verified)

- **Stack Name:** `resqnet-cloud` (`ap-south-1`)
- **API Base URL:** `https://83wpayr2oi.execute-api.ap-south-1.amazonaws.com/v1`
- **Live Web Operations Dashboard (HTTPS):** `https://83wpayr2oi.execute-api.ap-south-1.amazonaws.com/v1/dashboard`
- **API Key ID:** `rs8ni6rejb` *(value retrieved via `aws apigateway get-api-key --api-key rs8ni6rejb --include-value` and stored locally in gitignored `android/local.properties`)*
- **DynamoDB Table:** `resqnet-cloud-Reports`
- **S3 Attachments Bucket:** `resqnet-cloud-attachments-831140125288-ap-south-1`
- **Cognito User Pool ID:** `ap-south-1_666XcIxUW` (`ClientId: 6uusj154j480t04qr20lgsl7it`)
- **Lambda Function:** `resqnet-cloud-SosHandler`
- **SNS Topic ARN:** `arn:aws:sns:ap-south-1:831140125288:resqnet-cloud-Alerts`
- **CloudWatch Dashboard:** `resqnet-cloud-Operations`

---

## 9. Java Spring Boot Backend Deployment (`backend-java/`)

The modular **Java 21 Spring Boot 3.4** backend connects directly to your existing AWS services via **AWS SDK for Java v2** (zero destructive changes to DynamoDB or S3).

### Environment Variables (Never Commit Keys)
```powershell
$env:AWS_REGION = "ap-south-1"
$env:REPORTS_TABLE_NAME = "resqnet-cloud-Reports"
$env:ATTACHMENTS_BUCKET_NAME = "resqnet-cloud-attachments-831140125288-ap-south-1"
$env:ALERTS_TOPIC_ARN = "arn:aws:sns:ap-south-1:831140125288:resqnet-cloud-Alerts"
$env:COGNITO_USER_POOL_ID = "ap-south-1_666XcIxUW"
$env:COGNITO_CLIENT_ID = "6uusj154j480t04qr20lgsl7it"
$env:RESQNET_API_KEY = "<your-api-key>"
$env:RESQNET_REQUIRE_API_KEY = "true"
$env:GEMINI_API_KEY = "<backend-only-gemini-key>"
$env:OPENAI_API_KEY = "<backend-only-openai-key>"
```

### Run & Test Locally Against AWS ($0 Fixed Compute Cost)
```powershell
cd backend-java
mvn test
mvn spring-boot:run
```
Verify Actuator health: `http://localhost:8080/actuator/health` and `http://localhost:8080/v1/health`.

