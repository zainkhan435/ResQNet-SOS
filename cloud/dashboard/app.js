const CATEGORIES = ['TRAPPED', 'MEDICAL', 'FIRE', 'ACCIDENT', 'SECURITY', 'SUPPLIES', 'OTHER'];

const params = new URLSearchParams(window.location.search);
const inferredApiUrl = window.location.hostname.includes('execute-api.')
  ? `${window.location.origin}/${window.location.pathname.split('/').filter(Boolean)[0] || 'v1'}`
  : '';
const state = {
  mode: 'DISCONNECTED', // 'LIVE' | 'SYNTHETIC_DEMO' | 'DISCONNECTED'
  apiUrl: params.get('apiUrl') || sessionStorage.getItem('resqnet_api_url') || inferredApiUrl,
  apiKey: sessionStorage.getItem('resqnet_api_key') || '',
  reports: [],
  stats: null,
  timerId: null,
};

const apiUrlInput = document.getElementById('apiUrlInput');
const apiKeyInput = document.getElementById('apiKeyInput');
const statusDot = document.getElementById('statusDot');
const modeBadge = document.getElementById('modeBadge');
const connectionStatus = document.getElementById('connectionStatus');
const filterCategory = document.getElementById('filterCategory');
const filterStatus = document.getElementById('filterStatus');
const autoRefreshChk = document.getElementById('autoRefreshChk');

apiUrlInput.value = state.apiUrl;
apiKeyInput.value = state.apiKey;

function generateSyntheticDataset() {
  const now = Date.now();
  return [
    {
      v: 1,
      id: 'demo-sos-001',
      type: 'SOS',
      origin: 'demo-device-a',
      name: '[SYNTHETIC] Citizen Demo A',
      ts: now - 4 * 60_000,
      prio: 5,
      cat: 'TRAPPED',
      people: 4,
      injured: 2,
      text: '[SYNTHETIC DEMO] Flash flood water blocking ground exit, 2 people injured.',
      loc: { lat: 24.8607, lng: 67.0011, acc: 12 },
      ackStatus: 'NONE',
    },
    {
      v: 1,
      id: 'demo-sos-002',
      type: 'SOS',
      origin: 'demo-device-b',
      name: '[SYNTHETIC] Citizen Demo B',
      ts: now - 12 * 60_000,
      prio: 5,
      cat: 'MEDICAL',
      people: 2,
      injured: 1,
      text: '[SYNTHETIC DEMO] Urgent insulin and trauma kit requested at community hall.',
      loc: { lat: 24.8642, lng: 67.0085, acc: 18 },
      ackStatus: 'RESPONDER_ACK',
      ackBy: 'Responder Team Alpha',
    },
    {
      v: 1,
      id: 'demo-sos-003',
      type: 'SOS',
      origin: 'demo-device-c',
      name: '[SYNTHETIC] Citizen Demo C',
      ts: now - 28 * 60_000,
      prio: 3,
      cat: 'FIRE',
      people: 6,
      injured: 0,
      text: '[SYNTHETIC DEMO] Electrical transformer fire contained near block 4.',
      loc: { lat: 24.8571, lng: 67.0152, acc: 25 },
      ackStatus: 'RESOLVED',
      ackBy: 'Fire Unit 2',
    },
  ];
}

function computeStatsFromReports(reports) {
  const byCategory = Object.fromEntries(CATEGORIES.map((c) => [c, 0]));
  let activeUnacked = 0;
  let acknowledged = 0;
  let resolved = 0;
  let totalAffectedPeople = 0;
  let totalInjuredPeople = 0;

  for (const r of reports) {
    if (byCategory[r.cat] !== undefined) byCategory[r.cat] += 1;
    const ack = r.ackStatus || 'NONE';
    if (ack === 'RESOLVED') resolved += 1;
    else if (ack === 'RESPONDER_ACK') acknowledged += 1;
    else activeUnacked += 1;
    totalAffectedPeople += Number(r.people) || 0;
    totalInjuredPeople += Number(r.injured) || 0;
  }

  return {
    totalReports: reports.length,
    activeUnacked,
    acknowledged,
    resolved,
    totalAffectedPeople,
    totalInjuredPeople,
    byCategory,
  };
}

function setMode(mode, message) {
  state.mode = mode;
  statusDot.className = 'pulse-dot';
  modeBadge.className = 'mode-badge';
  if (mode === 'LIVE') {
    statusDot.classList.add('live');
    modeBadge.classList.add('live');
    modeBadge.textContent = 'LIVE AWS BACKEND CONNECTED';
  } else if (mode === 'SYNTHETIC_DEMO') {
    statusDot.classList.add('demo');
    modeBadge.classList.add('demo');
    modeBadge.textContent = 'SYNTHETIC DEMO MODE — NOT LIVE AWS';
  } else {
    modeBadge.textContent = 'DISCONNECTED';
  }
  connectionStatus.textContent = message;
}

function escapeHtml(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function render() {
  const catFilter = filterCategory.value;
  const statusFilter = filterStatus.value;
  const filtered = state.reports.filter((r) => {
    const matchesCat = !catFilter || r.cat === catFilter;
    const matchesStatus = !statusFilter || (r.ackStatus || 'NONE') === statusFilter;
    return matchesCat && matchesStatus;
  });

  const stats = state.stats || computeStatsFromReports(state.reports);
  document.getElementById('kpiTotal').textContent = stats.totalReports;
  document.getElementById('kpiActive').textContent = stats.activeUnacked;
  document.getElementById('kpiAcked').textContent = stats.acknowledged;
  document.getElementById('kpiResolved').textContent = stats.resolved;
  document.getElementById('kpiAffected').textContent = stats.totalAffectedPeople;
  document.getElementById('kpiInjured').textContent = stats.totalInjuredPeople;

  const maxCat = Math.max(1, ...CATEGORIES.map((c) => stats.byCategory[c] || 0));
  document.getElementById('categoryBars').innerHTML = CATEGORIES.map((c) => {
    const count = stats.byCategory[c] || 0;
    const pct = Math.round((count / maxCat) * 100);
    return `
      <div class="bar-row">
        <span>${c}</span>
        <div class="bar-track"><div class="bar-fill" style="width:${pct}%"></div></div>
        <strong>${count}</strong>
      </div>
    `;
  }).join('');

  const tbody = document.getElementById('reportsTbody');
  if (filtered.length === 0) {
    tbody.innerHTML = '<tr><td colspan="7" class="empty-cell">No matching reports.</td></tr>';
  } else {
    tbody.innerHTML = filtered.map((r) => {
      const prio = r.prio || 2;
      const ack = r.ackStatus || 'NONE';
      const ackClass = ack === 'RESOLVED' ? 'pill-resolved' : ack === 'RESPONDER_ACK' ? 'pill-ack' : 'pill-none';
      const locHtml = r.loc
        ? `<a class="map-link" target="_blank" rel="noopener noreferrer" href="https://www.openstreetmap.org/?mlat=${r.loc.lat}&mlon=${r.loc.lng}#map=16/${r.loc.lat}/${r.loc.lng}">${r.loc.lat.toFixed(4)}, ${r.loc.lng.toFixed(4)}</a>`
        : '<span class="muted">Unavailable</span>';
      const timeIso = new Date(r.ts).toISOString().replace('T', ' ').slice(0, 19);
      const relayText = Array.isArray(r.relayPath) && r.relayPath.length > 0
        ? `<div class="muted">Relay: ${r.relayPath.map(escapeHtml).join(' &rarr; ')}</div>`
        : '';
      const attachText = r.attachmentKey
        ? `<div class="muted">S3 Attachment: <code>${escapeHtml(r.attachmentKey)}</code></div>`
        : '';
      return `
        <tr>
          <td><span class="pill pill-p${prio}">P${prio}</span></td>
          <td><strong>${escapeHtml(r.cat)}</strong></td>
          <td><span class="pill ${ackClass}">${escapeHtml(ack)}</span></td>
          <td>
            <div>${escapeHtml(r.text)}</div>
            <div class="muted">${escapeHtml(r.name || r.origin)} &middot; <code>${escapeHtml(r.id.slice(0, 12))}</code></div>
            ${relayText}
            ${attachText}
          </td>
          <td>${Number(r.people) || 1} total / <strong>${Number(r.injured) || 0} injured</strong></td>
          <td>${locHtml}</td>
          <td class="muted">${timeIso}</td>
        </tr>
      `;
    }).join('');
  }

  document.getElementById('lastUpdatedText').textContent =
    `Updated: ${new Date().toLocaleTimeString()} (${filtered.length} shown)`;
}

async function fetchLiveAws() {
  const baseUrl = apiUrlInput.value.trim().replace(/\/+$/, '');
  const apiKey = apiKeyInput.value.trim();
  if (!baseUrl || !apiKey) {
    setMode('DISCONNECTED', 'Both API Base URL and x-api-key are required for live AWS queries.');
    return;
  }

  state.apiUrl = baseUrl;
  state.apiKey = apiKey;
  sessionStorage.setItem('resqnet_api_url', baseUrl);
  sessionStorage.setItem('resqnet_api_key', apiKey);

  try {
    const headers = { 'x-api-key': apiKey };
    const [sosRes, statsRes] = await Promise.all([
      fetch(`${baseUrl}/sos?limit=100`, { headers }),
      fetch(`${baseUrl}/stats`, { headers }),
    ]);

    if (!sosRes.ok || !statsRes.ok) {
      throw new Error(`API returned HTTP ${sosRes.status} / ${statsRes.status}`);
    }

    const sosData = await sosRes.json();
    const statsData = await statsRes.json();
    state.reports = sosData.items || [];
    state.stats = statsData;
    setMode('LIVE', `Connected to ${baseUrl}. Showing ${state.reports.length} live DynamoDB reports.`);
    render();
  } catch (err) {
    setMode('DISCONNECTED', `Failed to fetch live AWS backend: ${err.message}`);
  }
}

async function sendSyntheticDrillToLiveApi() {
  const baseUrl = apiUrlInput.value.trim().replace(/\/+$/, '');
  const apiKey = apiKeyInput.value.trim();
  if (!baseUrl || !apiKey) {
    setMode('DISCONNECTED', 'Configure API Base URL and x-api-key first before sending a live drill.');
    return;
  }

  const drillId = `drill-${crypto.randomUUID()}`;
  const payload = {
    v: 1,
    id: drillId,
    type: 'SOS',
    origin: 'dashboard-synthetic-drill',
    name: '[SYNTHETIC DRILL] Ops Console',
    ts: Date.now(),
    ttl: 1,
    cat: 'MEDICAL',
    people: 3,
    injured: 1,
    text: '[SYNTHETIC DRILL] Automated dashboard end-to-end verification report.',
    loc: { lat: 24.8607, lng: 67.0011, acc: 10 },
  };

  try {
    const res = await fetch(`${baseUrl}/sos`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-api-key': apiKey,
      },
      body: JSON.stringify(payload),
    });
    const data = await res.json();
    if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
    await fetchLiveAws();
    connectionStatus.textContent = `Synthetic drill ${drillId} persisted to DynamoDB (status: ${data.status}).`;
  } catch (err) {
    connectionStatus.textContent = `Live drill failed: ${err.message}`;
  }
}

document.getElementById('connectBtn').addEventListener('click', fetchLiveAws);
document.getElementById('refreshBtn').addEventListener('click', () => {
  if (state.mode === 'LIVE') fetchLiveAws();
  else render();
});
document.getElementById('syntheticModeBtn').addEventListener('click', () => {
  state.reports = generateSyntheticDataset();
  state.stats = computeStatsFromReports(state.reports);
  setMode('SYNTHETIC_DEMO', 'Loaded local synthetic demonstration dataset (not connected to AWS).');
  render();
});
document.getElementById('sendSyntheticLiveBtn').addEventListener('click', sendSyntheticDrillToLiveApi);

filterCategory.addEventListener('change', render);
filterStatus.addEventListener('change', render);
autoRefreshChk.addEventListener('change', () => {
  if (state.timerId) {
    clearInterval(state.timerId);
    state.timerId = null;
  }
  if (autoRefreshChk.checked) {
    state.timerId = setInterval(() => {
      if (state.mode === 'LIVE') fetchLiveAws();
    }, 15_000);
  }
});

render();
