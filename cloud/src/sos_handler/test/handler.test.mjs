import test from 'node:test';
import assert from 'node:assert/strict';
import { validatePayload, calculatePriority } from '../validator.mjs';
import { createSosStore } from '../store.mjs';
import { createHandler } from '../index.mjs';

function createMockEnv() {
  const items = new Map();
  const snsMessages = [];
  const metrics = [];

  const docClient = {
    async send(command) {
      const name = command.constructor.name;
      const input = command.input;
      if (name === 'PutCommand') {
        const key = input.Item.id;
        if (input.ConditionExpression === 'attribute_not_exists(id)' && items.has(key)) {
          const err = new Error('Conditional check failed');
          err.name = 'ConditionalCheckFailedException';
          throw err;
        }
        items.set(key, structuredClone(input.Item));
        return {};
      }
      if (name === 'GetCommand') {
        const found = items.get(input.Key.id);
        return { Item: found ? structuredClone(found) : undefined };
      }
      if (name === 'UpdateCommand') {
        const existing = items.get(input.Key.id);
        if (!existing) {
          const err = new Error('Missing item');
          err.name = 'ConditionalCheckFailedException';
          throw err;
        }
        if (
          input.ConditionExpression?.includes('ackStatus <> :resolved') &&
          existing.ackStatus === 'RESOLVED'
        ) {
          const err = new Error('Already resolved');
          err.name = 'ConditionalCheckFailedException';
          throw err;
        }
        existing.ackStatus = input.ExpressionAttributeValues[':ackStatus'];
        existing.ackId = input.ExpressionAttributeValues[':ackId'];
        existing.ackTs = input.ExpressionAttributeValues[':ackTs'];
        existing.ackBy = input.ExpressionAttributeValues[':ackBy'];
        existing.ackNote = input.ExpressionAttributeValues[':ackNote'];
        existing.updatedAt = input.ExpressionAttributeValues[':updatedAt'];
        return {};
      }
      if (name === 'QueryCommand') {
        const sosItems = [...items.values()]
          .filter((i) => i.entityType === 'SOS')
          .sort((a, b) => b.ts - a.ts);
        return { Items: sosItems.slice(0, input.Limit || 200) };
      }
      throw new Error(`Unsupported command: ${name}`);
    },
  };

  const snsClient = {
    async send(command) {
      snsMessages.push(command.input);
      return { MessageId: 'mock-sns-1' };
    },
  };

  const store = createSosStore({
    docClient,
    snsClient,
    tableName: 'ResQNet-Test-Reports',
    topicArn: 'arn:aws:sns:us-east-1:123456789012:ResQNet-Test-Alerts',
    emitMetricFn: (name, value) => metrics.push({ name, value }),
    logFn: () => {},
  });

  const handler = createHandler(() => ({
    store,
    presignUpload: async (key) => `https://s3.mock/${key}?upload=1`,
    presignDownload: async (key) => `https://s3.mock/${key}?download=1`,
  }));
  return { handler, items, snsMessages, metrics };
}

const validSos = {
  v: 1,
  id: 'sos-001',
  type: 'SOS',
  origin: 'device-a',
  name: 'Citizen A',
  ts: 1765301405000,
  ttl: 3,
  cat: 'TRAPPED',
  people: 4,
  injured: 2,
  text: 'Trapped on 2nd floor due to flash flood.',
  loc: { lat: 24.8607, lng: 67.0011, acc: 10 },
};

test('validator accepts valid SOS and calculates priority', () => {
  const res = validatePayload(validSos);
  assert.equal(res.ok, true);
  assert.equal(res.value.prio, 5);
  assert.equal(calculatePriority('SUPPLIES', 1, 0), 2);
});

test('validator rejects missing fields, bad coords, and wrong version', () => {
  const res = validatePayload({
    v: 2,
    id: '',
    type: 'SOS',
    origin: 'dev',
    ts: -1,
    cat: 'INVALID',
    people: 0,
    injured: -2,
    text: '   ',
    loc: { lat: 120, lng: -200 },
  });
  assert.equal(res.ok, false);
  assert.ok(res.errors.length >= 6);
});

test('POST /sos stores new SOS, publishes SNS once, and deduplicates retries', async () => {
  const { handler, items, snsMessages, metrics } = createMockEnv();

  const first = await handler({
    httpMethod: 'POST',
    path: '/v1/sos',
    body: JSON.stringify(validSos),
  });
  assert.equal(first.statusCode, 201);
  const firstBody = JSON.parse(first.body);
  assert.equal(firstBody.status, 'CREATED');
  assert.equal(firstBody.snsPublished, true);
  assert.equal(items.size, 1);
  assert.equal(snsMessages.length, 1);

  const duplicate = await handler({
    httpMethod: 'POST',
    path: '/v1/sos',
    body: JSON.stringify(validSos),
  });
  assert.equal(duplicate.statusCode, 200);
  const dupBody = JSON.parse(duplicate.body);
  assert.equal(dupBody.status, 'DUPLICATE_IGNORED');
  assert.equal(dupBody.snsPublished, false);
  assert.equal(snsMessages.length, 1);
  assert.ok(metrics.some((m) => m.name === 'SosDuplicateIgnored'));
});

test('POST /sos applies ACK and prevents RESOLVED downgrade', async () => {
  const { handler } = createMockEnv();

  await handler({ httpMethod: 'POST', path: '/sos', body: JSON.stringify(validSos) });

  const ackRes = await handler({
    httpMethod: 'POST',
    path: '/sos',
    body: JSON.stringify({
      v: 1,
      id: 'ack-001',
      type: 'ACK',
      origin: 'device-b',
      name: 'Responder B',
      ts: 1765301500000,
      ref: 'sos-001',
      ackStatus: 'RESPONDER_ACK',
      text: 'Dispatching boat team',
    }),
  });
  assert.equal(ackRes.statusCode, 200);
  assert.equal(JSON.parse(ackRes.body).status, 'ACK_APPLIED');

  const resolveRes = await handler({
    httpMethod: 'POST',
    path: '/sos',
    body: JSON.stringify({
      v: 1,
      id: 'ack-002',
      type: 'ACK',
      origin: 'device-b',
      ts: 1765301600000,
      ref: 'sos-001',
      ackStatus: 'RESOLVED',
    }),
  });
  assert.equal(resolveRes.statusCode, 200);

  // Attempt to downgrade back to RESPONDER_ACK
  const downgradeRes = await handler({
    httpMethod: 'POST',
    path: '/sos',
    body: JSON.stringify({
      v: 1,
      id: 'ack-003',
      type: 'ACK',
      origin: 'device-c',
      ts: 1765301700000,
      ref: 'sos-001',
      ackStatus: 'RESPONDER_ACK',
    }),
  });
  assert.equal(JSON.parse(downgradeRes.body).status, 'ALREADY_RESOLVED');

  const detail = await handler({ httpMethod: 'GET', path: '/sos/sos-001', pathParameters: { id: 'sos-001' } });
  assert.equal(detail.statusCode, 200);
  assert.equal(JSON.parse(detail.body).item.ackStatus, 'RESOLVED');
});

test('GET /sos and GET /stats return accurate counts and filters', async () => {
  const { handler } = createMockEnv();

  await handler({ httpMethod: 'POST', path: '/sos', body: JSON.stringify(validSos) });
  await handler({
    httpMethod: 'POST',
    path: '/sos',
    body: JSON.stringify({
      ...validSos,
      id: 'sos-002',
      cat: 'MEDICAL',
      people: 2,
      injured: 1,
      ts: 1765301409000,
    }),
  });

  const list = await handler({
    httpMethod: 'GET',
    path: '/sos',
    queryStringParameters: { cat: 'MEDICAL' },
  });
  assert.equal(list.statusCode, 200);
  const listBody = JSON.parse(list.body);
  assert.equal(listBody.count, 1);
  assert.equal(listBody.items[0].id, 'sos-002');

  const stats = await handler({ httpMethod: 'GET', path: '/stats' });
  assert.equal(stats.statusCode, 200);
  const statsBody = JSON.parse(stats.body);
  assert.equal(statsBody.totalReports, 2);
  assert.equal(statsBody.activeUnacked, 2);
  assert.equal(statsBody.totalAffectedPeople, 6);
  assert.equal(statsBody.totalInjuredPeople, 3);
  assert.equal(statsBody.byCategory.TRAPPED, 1);
  assert.equal(statsBody.byCategory.MEDICAL, 1);
});

test('GET /health returns 200 and invalid JSON returns 400', async () => {
  const { handler } = createMockEnv();
  const health = await handler({ httpMethod: 'GET', path: '/health' });
  assert.equal(health.statusCode, 200);
  assert.equal(JSON.parse(health.body).ok, true);

  const badJson = await handler({ httpMethod: 'POST', path: '/sos', body: '{bad' });
  assert.equal(badJson.statusCode, 400);

  const dash = await handler({ httpMethod: 'GET', path: '/dashboard' });
  assert.equal(dash.statusCode, 200);
  assert.match(dash.headers['Content-Type'], /text\/html/);
  assert.match(dash.body, /ResQNet Cloud Operations Center/);

  const cfg = await handler({ httpMethod: 'GET', path: '/config' });
  assert.equal(cfg.statusCode, 200);
  assert.equal(JSON.parse(cfg.body).ok, true);

  const presignPut = await handler({
    httpMethod: 'POST',
    path: '/attachments/presign',
    body: JSON.stringify({ sosId: 'sos-001', contentType: 'image/jpeg' }),
  });
  assert.equal(presignPut.statusCode, 200);
  const putBody = JSON.parse(presignPut.body);
  assert.match(putBody.objectKey, /^attachments\/sos-001-/);

  const relayRes = await handler({
    httpMethod: 'POST',
    path: '/sos',
    body: JSON.stringify({
      ...validSos,
      id: 'sos-relay-1',
      relayPath: ['Phone A', 'Phone B', 'Phone C'],
      reachedDevices: ['Phone B', 'Phone C'],
      attachmentKey: putBody.objectKey,
    }),
  });
  assert.equal(relayRes.statusCode, 201);
  const detail = await handler({ httpMethod: 'GET', path: '/sos/sos-relay-1', pathParameters: { id: 'sos-relay-1' } });
  assert.deepEqual(JSON.parse(detail.body).item.relayPath, ['Phone A', 'Phone B', 'Phone C']);
});
