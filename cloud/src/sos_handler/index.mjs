import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { DynamoDBClient } from '@aws-sdk/client-dynamodb';
import { DynamoDBDocumentClient } from '@aws-sdk/lib-dynamodb';
import { SNSClient } from '@aws-sdk/client-sns';
import { S3Client, PutObjectCommand, GetObjectCommand } from '@aws-sdk/client-s3';
import { getSignedUrl } from '@aws-sdk/s3-request-presigner';
import { validatePayload, PROTOCOL_VERSION } from './validator.mjs';
import { createSosStore } from './store.mjs';
import { emitMetric, logEvent } from './metrics.mjs';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
let cachedDashboardHtml = null;

function loadDashboardHtml() {
  if (cachedDashboardHtml) return cachedDashboardHtml;
  const candidateDirs = [
    path.join(__dirname, 'public'),
    path.resolve(__dirname, '..', '..', 'dashboard'),
  ];
  const dir = candidateDirs.find((d) => fs.existsSync(path.join(d, 'index.html')));
  if (!dir) return null;

  const html = fs.readFileSync(path.join(dir, 'index.html'), 'utf8');
  const css = fs.readFileSync(path.join(dir, 'styles.css'), 'utf8');
  const js = fs.readFileSync(path.join(dir, 'app.js'), 'utf8');
  cachedDashboardHtml = html
    .replace('<link rel="stylesheet" href="styles.css" />', `<style>\n${css}\n</style>`)
    .replace('<script src="app.js"></script>', `<script>\n${js}\n</script>`);
  return cachedDashboardHtml;
}

function extractCognitoEmail(headers = {}) {
  const auth = headers.Authorization || headers.authorization;
  if (!auth || !auth.startsWith('Bearer ')) return null;
  const token = auth.slice(7).trim();
  const parts = token.split('.');
  if (parts.length !== 3) return null;
  try {
    const payloadJson = Buffer.from(parts[1], 'base64url').toString('utf8');
    const claims = JSON.parse(payloadJson);
    return typeof claims.email === 'string' ? claims.email : (typeof claims['cognito:username'] === 'string' ? claims['cognito:username'] : null);
  } catch {
    return null;
  }
}

let cachedDeps = null;

function getDefaultDeps() {
  if (!cachedDeps) {
    const ddb = new DynamoDBClient({});
    const docClient = DynamoDBDocumentClient.from(ddb, {
      marshallOptions: { removeUndefinedValues: true },
    });
    const snsClient = new SNSClient({});
    const s3Client = new S3Client({});
    const store = createSosStore({
      docClient,
      snsClient,
      tableName: process.env.REPORTS_TABLE_NAME,
      topicArn: process.env.ALERTS_TOPIC_ARN,
      emitMetricFn: emitMetric,
      logFn: logEvent,
    });
    cachedDeps = {
      store,
      presignUpload: async (key, contentType) => {
        const bucket = process.env.ATTACHMENTS_BUCKET_NAME;
        if (!bucket) throw new Error('ATTACHMENTS_BUCKET_NAME not configured');
        const cmd = new PutObjectCommand({
          Bucket: bucket,
          Key: key,
          ContentType: contentType || 'application/octet-stream',
        });
        return getSignedUrl(s3Client, cmd, { expiresIn: 300 });
      },
      presignDownload: async (key) => {
        const bucket = process.env.ATTACHMENTS_BUCKET_NAME;
        if (!bucket) throw new Error('ATTACHMENTS_BUCKET_NAME not configured');
        const cmd = new GetObjectCommand({ Bucket: bucket, Key: key });
        return getSignedUrl(s3Client, cmd, { expiresIn: 900 });
      },
    };
  }
  return cachedDeps;
}

function corsHeaders() {
  const origin = process.env.ALLOWED_ORIGIN || '*';
  return {
    'Content-Type': 'application/json',
    'Access-Control-Allow-Origin': origin,
    'Access-Control-Allow-Headers': 'Content-Type,x-api-key,Authorization',
    'Access-Control-Allow-Methods': 'GET,POST,OPTIONS',
  };
}

function response(statusCode, body) {
  return {
    statusCode,
    headers: corsHeaders(),
    body: JSON.stringify(body),
  };
}

export function createHandler(depsFactory = getDefaultDeps) {
  return async function handler(event) {
    const method = (event.httpMethod || event.requestContext?.http?.method || 'GET').toUpperCase();
    const rawPath = event.resource || event.path || '/';
    const pathName = rawPath.replace(/^\/v\d+(?=\/)/, '');

    if (method === 'OPTIONS') {
      return response(204, {});
    }

    try {
      if (method === 'GET' && pathName === '/dashboard') {
        const html = loadDashboardHtml();
        if (!html) {
          return response(404, { ok: false, error: 'DASHBOARD_NOT_BUNDLED' });
        }
        return {
          statusCode: 200,
          headers: {
            'Content-Type': 'text/html; charset=utf-8',
            'Cache-Control': 'public, max-age=300',
          },
          body: html,
        };
      }

      if (method === 'GET' && pathName === '/health') {
        return response(200, {
          ok: true,
          service: 'resqnet-cloud',
          protocolVersion: PROTOCOL_VERSION,
          timestamp: new Date().toISOString(),
        });
      }

      if (method === 'GET' && pathName === '/config') {
        return response(200, {
          ok: true,
          region: process.env.AWS_REGION || 'ap-south-1',
          cognitoUserPoolId: process.env.COGNITO_USER_POOL_ID || '',
          cognitoClientId: process.env.COGNITO_CLIENT_ID || '',
          attachmentsEnabled: Boolean(process.env.ATTACHMENTS_BUCKET_NAME),
        });
      }

      const deps = depsFactory();
      const store = deps.store || deps;

      if (method === 'POST' && pathName === '/attachments/presign') {
        const body = typeof event.body === 'string' ? JSON.parse(event.body || '{}') : (event.body || {});
        const sosId = String(body.sosId || '').replace(/[^a-zA-Z0-9_-]/g, '').slice(0, 64);
        const contentType = String(body.contentType || 'image/jpeg').slice(0, 64);
        if (!sosId) {
          return response(400, { ok: false, error: 'MISSING_SOS_ID' });
        }
        const ext = contentType.includes('png') ? 'png' : 'jpg';
        const objectKey = `attachments/${sosId}-${Date.now()}.${ext}`;
        const uploadUrl = await deps.presignUpload(objectKey, contentType);
        emitMetric('AttachmentPresigned', 1, { sosId });
        return response(200, { ok: true, objectKey, uploadUrl, expiresInSeconds: 300 });
      }

      if (method === 'GET' && pathName === '/attachments/presign') {
        const key = String(event.queryStringParameters?.key || '').trim();
        if (!key.startsWith('attachments/') || key.includes('..')) {
          return response(400, { ok: false, error: 'INVALID_ATTACHMENT_KEY' });
        }
        const downloadUrl = await deps.presignDownload(key);
        return response(200, { ok: true, objectKey: key, downloadUrl, expiresInSeconds: 900 });
      }

      if (method === 'POST' && pathName === '/sos') {
        let parsed;
        try {
          parsed = typeof event.body === 'string' ? JSON.parse(event.body || '{}') : (event.body || {});
        } catch {
          emitMetric('ValidationError', 1, { reason: 'INVALID_JSON' });
          return response(400, {
            ok: false,
            error: 'INVALID_JSON',
            details: ['Request body is not valid JSON'],
          });
        }

        const validation = validatePayload(parsed);
        if (!validation.ok) {
          emitMetric('ValidationError', 1, { count: validation.errors.length });
          logEvent('WARN', 'VALIDATION_FAILED', { errors: validation.errors });
          return response(400, {
            ok: false,
            error: 'VALIDATION_ERROR',
            details: validation.errors,
          });
        }

        const msg = validation.value;
        const cognitoEmail = extractCognitoEmail(event.headers);
        if (cognitoEmail && msg.type === 'SOS') {
          msg.syncedByEmail = cognitoEmail;
        }
        const result = msg.type === 'SOS'
          ? await store.ingestSos(msg)
          : await store.applyAck(msg);
        return response(result.statusCode, result.body);
      }

      if (method === 'GET' && pathName === '/sos') {
        const qs = event.queryStringParameters || {};
        const data = await store.listSos({
          cat: qs.cat,
          ackStatus: qs.ackStatus,
          limit: qs.limit,
        });
        return response(200, data);
      }

      if (method === 'GET' && (pathName === '/sos/{id}' || pathName.startsWith('/sos/'))) {
        const id = event.pathParameters?.id || decodeURIComponent(pathName.slice('/sos/'.length));
        if (!id) {
          return response(400, { ok: false, error: 'MISSING_ID' });
        }
        const item = await store.getSosById(id);
        if (!item) {
          return response(404, { ok: false, error: 'NOT_FOUND', id });
        }
        return response(200, { ok: true, item });
      }

      if (method === 'GET' && pathName === '/stats') {
        const stats = await store.getStats();
        return response(200, stats);
      }

      return response(404, { ok: false, error: 'ROUTE_NOT_FOUND', method, path: pathName });
    } catch (err) {
      logEvent('ERROR', 'UNHANDLED_EXCEPTION', { message: err.message });
      return response(500, {
        ok: false,
        error: 'INTERNAL_SERVER_ERROR',
      });
    }
  };
}

export const handler = createHandler();
