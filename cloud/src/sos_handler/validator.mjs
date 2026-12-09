export const PROTOCOL_VERSION = 1;

export const ALLOWED_CATEGORIES = Object.freeze([
  'MEDICAL',
  'TRAPPED',
  'FIRE',
  'ACCIDENT',
  'SECURITY',
  'SUPPLIES',
  'OTHER',
]);

export const ALLOWED_ACK_STATUSES = Object.freeze([
  'RESPONDER_ACK',
  'RESOLVED',
]);

const CATEGORY_BASE_PRIORITY = Object.freeze({
  TRAPPED: 5,
  MEDICAL: 4,
  FIRE: 4,
  ACCIDENT: 4,
  SECURITY: 3,
  SUPPLIES: 2,
  OTHER: 2,
});

export function calculatePriority(cat, people = 1, injured = 0) {
  const base = CATEGORY_BASE_PRIORITY[cat] ?? 2;
  let score = base;
  if (injured >= 1) score += 1;
  if (people >= 5) score += 1;
  return Math.max(1, Math.min(5, score));
}

function isNonEmptyString(val, maxLen) {
  return typeof val === 'string' && val.trim().length > 0 && val.length <= maxLen;
}

function validateLocation(loc, errors) {
  if (loc === undefined || loc === null) return null;
  if (typeof loc !== 'object' || Array.isArray(loc)) {
    errors.push('loc must be an object with lat and lng');
    return null;
  }
  const { lat, lng, acc } = loc;
  if (typeof lat !== 'number' || !Number.isFinite(lat) || lat < -90 || lat > 90) {
    errors.push('loc.lat must be a finite number between -90 and 90');
  }
  if (typeof lng !== 'number' || !Number.isFinite(lng) || lng < -180 || lng > 180) {
    errors.push('loc.lng must be a finite number between -180 and 180');
  }
  if (acc !== undefined && acc !== null && (typeof acc !== 'number' || !Number.isFinite(acc) || acc < 0)) {
    errors.push('loc.acc must be a non-negative finite number');
  }
  return {
    lat,
    lng,
    ...(typeof acc === 'number' ? { acc } : {}),
  };
}

export function validatePayload(raw) {
  const errors = [];
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) {
    return { ok: false, errors: ['Request body must be a JSON object'] };
  }

  if (raw.v !== PROTOCOL_VERSION) {
    errors.push(`v must equal ${PROTOCOL_VERSION}`);
  }
  if (!isNonEmptyString(raw.id, 64)) {
    errors.push('id must be a non-empty string (max 64 chars)');
  }
  if (!isNonEmptyString(raw.origin, 64)) {
    errors.push('origin must be a non-empty string (max 64 chars)');
  }
  if (raw.name !== undefined && raw.name !== null && (typeof raw.name !== 'string' || raw.name.length > 64)) {
    errors.push('name must be a string up to 64 chars');
  }
  if (typeof raw.ts !== 'number' || !Number.isFinite(raw.ts) || raw.ts <= 0) {
    errors.push('ts must be a positive epoch timestamp in milliseconds');
  }
  if (raw.ttl !== undefined && (!Number.isInteger(raw.ttl) || raw.ttl < 0 || raw.ttl > 6)) {
    errors.push('ttl must be an integer between 0 and 6');
  }

  if (raw.type === 'SOS') {
    if (!ALLOWED_CATEGORIES.includes(raw.cat)) {
      errors.push(`cat must be one of ${ALLOWED_CATEGORIES.join(', ')}`);
    }
    const people = raw.people ?? 1;
    const injured = raw.injured ?? 0;
    if (!Number.isInteger(people) || people < 1 || people > 10000) {
      errors.push('people must be an integer between 1 and 10000');
    }
    if (!Number.isInteger(injured) || injured < 0 || injured > 10000) {
      errors.push('injured must be an integer between 0 and 10000');
    }
    if (!isNonEmptyString(raw.text, 1000)) {
      errors.push('text must be a non-empty string (max 1000 chars)');
    }
    const loc = validateLocation(raw.loc, errors);
    if (errors.length > 0) {
      return { ok: false, errors };
    }
    const prio = Number.isInteger(raw.prio) && raw.prio >= 1 && raw.prio <= 5
      ? raw.prio
      : calculatePriority(raw.cat, people, injured);

    const normalizedAck = ALLOWED_ACK_STATUSES.includes(raw.ackStatus)
      ? raw.ackStatus
      : 'NONE';

    const relayPath = Array.isArray(raw.relayPath)
      ? raw.relayPath.filter((x) => typeof x === 'string' && x.trim().length > 0).map((x) => x.trim().slice(0, 64)).slice(0, 16)
      : null;

    const reachedDevices = Array.isArray(raw.reachedDevices)
      ? raw.reachedDevices.filter((x) => typeof x === 'string' && x.trim().length > 0).map((x) => x.trim().slice(0, 64)).slice(0, 32)
      : null;

    const attachmentKey = isNonEmptyString(raw.attachmentKey, 256) ? raw.attachmentKey.trim() : null;
    const expiresAt = typeof raw.expiresAt === 'number' && Number.isFinite(raw.expiresAt) && raw.expiresAt > 0
      ? Math.trunc(raw.expiresAt)
      : null;

    return {
      ok: true,
      value: {
        v: PROTOCOL_VERSION,
        id: raw.id.trim(),
        type: 'SOS',
        origin: raw.origin.trim(),
        name: raw.name ? raw.name.trim() : null,
        ts: Math.trunc(raw.ts),
        ttl: raw.ttl ?? 4,
        prio,
        cat: raw.cat,
        people,
        injured,
        text: raw.text.trim(),
        loc,
        ackStatus: normalizedAck,
        expiresAt,
        relayPath,
        reachedDevices,
        attachmentKey,
      },
    };
  }

  if (raw.type === 'ACK') {
    if (!isNonEmptyString(raw.ref, 64)) {
      errors.push('ref must be a non-empty string referencing the SOS id');
    }
    if (!ALLOWED_ACK_STATUSES.includes(raw.ackStatus)) {
      errors.push(`ackStatus must be one of ${ALLOWED_ACK_STATUSES.join(', ')}`);
    }
    if (raw.text !== undefined && raw.text !== null && (typeof raw.text !== 'string' || raw.text.length > 1000)) {
      errors.push('text must be a string up to 1000 chars');
    }
    if (errors.length > 0) {
      return { ok: false, errors };
    }
    return {
      ok: true,
      value: {
        v: PROTOCOL_VERSION,
        id: raw.id.trim(),
        type: 'ACK',
        origin: raw.origin.trim(),
        name: raw.name ? raw.name.trim() : null,
        ts: Math.trunc(raw.ts),
        ttl: raw.ttl ?? 3,
        ref: raw.ref.trim(),
        ackStatus: raw.ackStatus,
        text: raw.text ? raw.text.trim() : null,
      },
    };
  }

  errors.push('type must be SOS or ACK for cloud ingestion');
  return { ok: false, errors };
}
