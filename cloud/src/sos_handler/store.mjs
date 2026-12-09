import {
  PutCommand,
  GetCommand,
  UpdateCommand,
  QueryCommand,
} from '@aws-sdk/lib-dynamodb';
import { PublishCommand } from '@aws-sdk/client-sns';
import { ALLOWED_CATEGORIES } from './validator.mjs';

export function createSosStore({ docClient, snsClient, tableName, topicArn, emitMetricFn, logFn }) {
  async function publishSnsAlert(sos) {
    if (!topicArn || !snsClient) return false;
    const locSummary = sos.loc
      ? `Location: ${sos.loc.lat.toFixed(5)}, ${sos.loc.lng.toFixed(5)}`
      : 'Location: Unavailable';
    const subject = `[ResQNet P${sos.prio}] ${sos.cat} Emergency Report`;
    const message = [
      'ResQNet Emergency Alert Synced',
      `ID: ${sos.id}`,
      `Category: ${sos.cat} | Priority: ${sos.prio}/5`,
      `Affected: ${sos.people} | Injured: ${sos.injured}`,
      `Sender: ${sos.name || sos.origin}`,
      locSummary,
      `Details: ${sos.text}`,
      `ReportedAt: ${new Date(sos.ts).toISOString()}`,
    ].join('\n');

    try {
      await snsClient.send(
        new PublishCommand({
          TopicArn: topicArn,
          Subject: subject.slice(0, 100),
          Message: message,
        })
      );
      emitMetricFn?.('SnsPublished', 1, { sosId: sos.id, cat: sos.cat });
      return true;
    } catch (err) {
      logFn?.('WARN', 'SNS_PUBLISH_FAILED', { sosId: sos.id, error: err.message });
      return false;
    }
  }

  async function ingestSos(sos) {
    const nowIso = new Date().toISOString();
    const item = {
      ...sos,
      entityType: 'SOS',
      syncedAt: nowIso,
      updatedAt: nowIso,
    };

    try {
      await docClient.send(
        new PutCommand({
          TableName: tableName,
          Item: item,
          ConditionExpression: 'attribute_not_exists(id)',
        })
      );
      emitMetricFn?.('SosCreated', 1, { sosId: sos.id, cat: sos.cat, prio: sos.prio });
      const snsPublished = await publishSnsAlert(item);
      return {
        statusCode: 201,
        body: {
          ok: true,
          status: 'CREATED',
          id: sos.id,
          snsPublished,
        },
      };
    } catch (err) {
      if (err?.name === 'ConditionalCheckFailedException') {
        // Also upgrade ackStatus monotonically if the synced SOS already reflects RESOLVED/RESPONDER_ACK
        if (sos.ackStatus && sos.ackStatus !== 'NONE') {
          await upgradeAckStatus(sos.id, sos.ackStatus, sos.id, sos.ts, null, sos.name || sos.origin);
        }
        emitMetricFn?.('SosDuplicateIgnored', 1, { sosId: sos.id });
        return {
          statusCode: 200,
          body: {
            ok: true,
            status: 'DUPLICATE_IGNORED',
            id: sos.id,
            snsPublished: false,
          },
        };
      }
      throw err;
    }
  }

  async function upgradeAckStatus(sosId, nextStatus, ackId, ackTs, ackText, ackBy) {
    const nowIso = new Date().toISOString();
    const isResolved = nextStatus === 'RESOLVED';
    const condition = isResolved
      ? 'attribute_exists(id)'
      : 'attribute_exists(id) AND (attribute_not_exists(ackStatus) OR ackStatus <> :resolved)';

    try {
      await docClient.send(
        new UpdateCommand({
          TableName: tableName,
          Key: { id: sosId },
          ConditionExpression: condition,
          UpdateExpression:
            'SET ackStatus = :ackStatus, ackId = :ackId, ackTs = :ackTs, ackBy = :ackBy, ackNote = :ackNote, updatedAt = :updatedAt',
          ExpressionAttributeValues: {
            ':ackStatus': nextStatus,
            ':ackId': ackId,
            ':ackTs': ackTs,
            ':ackBy': ackBy || 'Responder',
            ':ackNote': ackText || null,
            ':updatedAt': nowIso,
            ...(isResolved ? {} : { ':resolved': 'RESOLVED' }),
          },
        })
      );
      return 'APPLIED';
    } catch (err) {
      if (err?.name === 'ConditionalCheckFailedException') {
        const existing = await getSosById(sosId);
        return existing ? 'ALREADY_RESOLVED' : 'SOS_NOT_FOUND';
      }
      throw err;
    }
  }

  async function applyAck(ack) {
    // Store ACK item idempotently so no acknowledgement is lost
    try {
      await docClient.send(
        new PutCommand({
          TableName: tableName,
          Item: {
            ...ack,
            entityType: 'ACK',
            syncedAt: new Date().toISOString(),
          },
          ConditionExpression: 'attribute_not_exists(id)',
        })
      );
    } catch (err) {
      if (err?.name !== 'ConditionalCheckFailedException') throw err;
    }

    const outcome = await upgradeAckStatus(
      ack.ref,
      ack.ackStatus,
      ack.id,
      ack.ts,
      ack.text,
      ack.name || ack.origin
    );

    if (outcome === 'SOS_NOT_FOUND') {
      return {
        statusCode: 202,
        body: {
          ok: true,
          status: 'ACK_RECORDED_PENDING_SOS',
          id: ack.id,
          ref: ack.ref,
          ackStatus: ack.ackStatus,
        },
      };
    }

    emitMetricFn?.('AckApplied', 1, { ref: ack.ref, ackStatus: ack.ackStatus });
    return {
      statusCode: 200,
      body: {
        ok: true,
        status: outcome === 'ALREADY_RESOLVED' ? 'ALREADY_RESOLVED' : 'ACK_APPLIED',
        id: ack.id,
        ref: ack.ref,
        ackStatus: ack.ackStatus,
      },
    };
  }

  async function queryAllSos(limit = 200) {
    const res = await docClient.send(
      new QueryCommand({
        TableName: tableName,
        IndexName: 'ByTypeTsIndex',
        KeyConditionExpression: 'entityType = :et',
        ExpressionAttributeValues: { ':et': 'SOS' },
        ScanIndexForward: false,
        Limit: limit,
      })
    );
    return res.Items || [];
  }

  async function listSos({ cat, ackStatus, limit = 50 } = {}) {
    const safeLimit = Math.max(1, Math.min(200, Number(limit) || 50));
    const items = await queryAllSos(200);
    const filtered = items
      .filter((item) => (!cat || item.cat === cat))
      .filter((item) => (!ackStatus || (item.ackStatus || 'NONE') === ackStatus))
      .slice(0, safeLimit)
      .map(sanitizeReport);

    return {
      ok: true,
      count: filtered.length,
      items: filtered,
    };
  }

  async function getSosById(id) {
    const res = await docClient.send(
      new GetCommand({
        TableName: tableName,
        Key: { id },
      })
    );
    if (!res.Item || res.Item.entityType !== 'SOS') return null;
    return sanitizeReport(res.Item);
  }

  async function getStats() {
    const items = await queryAllSos(500);
    const byCategory = Object.fromEntries(ALLOWED_CATEGORIES.map((c) => [c, 0]));
    let activeUnacked = 0;
    let acknowledged = 0;
    let resolved = 0;
    let totalAffectedPeople = 0;
    let totalInjuredPeople = 0;

    for (const item of items) {
      if (byCategory[item.cat] !== undefined) {
        byCategory[item.cat] += 1;
      }
      const status = item.ackStatus || 'NONE';
      if (status === 'RESOLVED') resolved += 1;
      else if (status === 'RESPONDER_ACK') acknowledged += 1;
      else activeUnacked += 1;

      totalAffectedPeople += Number(item.people) || 0;
      totalInjuredPeople += Number(item.injured) || 0;
    }

    return {
      ok: true,
      totalReports: items.length,
      activeUnacked,
      acknowledged,
      resolved,
      totalAffectedPeople,
      totalInjuredPeople,
      byCategory,
    };
  }

  return {
    ingestSos,
    applyAck,
    listSos,
    getSosById,
    getStats,
  };
}

function sanitizeReport(item) {
  return {
    v: item.v,
    id: item.id,
    type: item.type,
    origin: item.origin,
    name: item.name ?? null,
    ts: item.ts,
    prio: item.prio,
    cat: item.cat,
    people: item.people,
    injured: item.injured,
    text: item.text,
    loc: item.loc ?? null,
    ackStatus: item.ackStatus || 'NONE',
    ackBy: item.ackBy ?? null,
    ackNote: item.ackNote ?? null,
    ackTs: item.ackTs ?? null,
    relayPath: item.relayPath ?? null,
    reachedDevices: item.reachedDevices ?? null,
    attachmentKey: item.attachmentKey ?? null,
    expiresAt: item.expiresAt ?? null,
    syncedByEmail: item.syncedByEmail ?? null,
    syncedAt: item.syncedAt,
    updatedAt: item.updatedAt,
  };
}
