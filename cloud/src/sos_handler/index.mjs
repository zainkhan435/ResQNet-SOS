import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { DynamoDBClient } from '@aws-sdk/client-dynamodb';
import { DynamoDBDocumentClient } from '@aws-sdk/lib-dynamodb';
import { SNSClient } from '@aws-sdk/client-sns';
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

let cachedStore = null;

function getDefaultStore() {
  if (!cachedStore) {
    const ddb = new DynamoDBClient({});
    const docClient = DynamoDBDocumentClient.from(ddb, {
      marshallOptions: { removeUndefinedValues: true },
    });
    const snsClient = new SNSClient({});
    cachedStore = createSosStore({
      docClient,
      snsClient,
      tableName: process.env.REPORTS_TABLE_NAME,
      topicArn: process.env.ALERTS_TOPIC_ARN,
      emitMetricFn: emitMetric,
      logFn: logEvent,
    });
  }
  return cachedStore;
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

export function createHandler(storeFactory = getDefaultStore) {
  return async function handler(event) {
    const method = (event.httpMethod || event.requestContext?.http?.method || 'GET').toUpperCase();
    const rawPath = event.resource || event.path || '/';
    const path = rawPath.replace(/^\/v\d+(?=\/)/, '');

    if (method === 'OPTIONS') {
      return response(204, {});
    }

    try {
      if (method === 'GET' && path === '/dashboard') {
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

      if (method === 'GET' && path === '/health') {
        return response(200, {
          ok: true,
          service: 'resqnet-cloud',
          protocolVersion: PROTOCOL_VERSION,
          timestamp: new Date().toISOString(),
        });
      }

      const store = storeFactory();

      if (method === 'POST' && path === '/sos') {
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
        const result = msg.type === 'SOS'
          ? await store.ingestSos(msg)
          : await store.applyAck(msg);
        return response(result.statusCode, result.body);
      }

      if (method === 'GET' && path === '/sos') {
        const qs = event.queryStringParameters || {};
        const data = await store.listSos({
          cat: qs.cat,
          ackStatus: qs.ackStatus,
          limit: qs.limit,
        });
        return response(200, data);
      }

      if (method === 'GET' && (path === '/sos/{id}' || path.startsWith('/sos/'))) {
        const id = event.pathParameters?.id || decodeURIComponent(path.slice('/sos/'.length));
        if (!id) {
          return response(400, { ok: false, error: 'MISSING_ID' });
        }
        const item = await store.getSosById(id);
        if (!item) {
          return response(404, { ok: false, error: 'NOT_FOUND', id });
        }
        return response(200, { ok: true, item });
      }

      if (method === 'GET' && path === '/stats') {
        const stats = await store.getStats();
        return response(200, stats);
      }

      return response(404, { ok: false, error: 'ROUTE_NOT_FOUND', method, path });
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
