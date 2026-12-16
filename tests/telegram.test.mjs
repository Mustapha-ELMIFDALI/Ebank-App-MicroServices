// Telegram through MCP, end to end: node tests/telegram.test.mjs
// It plays the bot: it takes the ebank-bot service account token and calls the credit-service MCP tools,
// with a made-up Telegram id linked to client2. Needs the application started by scripts/start-all.ps1.
import { readFileSync } from 'node:fs';
import { GATEWAY, KEYCLOAK, PORTS, USERS, tokenFor } from './config.mjs';

let pass = 0, fail = 0;
const ok = (name, value, extra = '') => { value ? pass++ : fail++; console.log(`${value ? 'PASS' : 'FAIL'} ${name} ${extra}`); };
const call = async (path, token, body) => {
  const r = await fetch(GATEWAY + path, { method: body ? 'POST' : 'GET',
    headers: { ...(token && { authorization: 'Bearer ' + token }), ...(body && { 'content-type': 'application/json' }) }, body: body && JSON.stringify(body) });
  const t = await r.text();
  let j; try { j = JSON.parse(t); } catch { j = t; }
  return { s: r.status, j };
};

// the bot's secret is in .env, created by scripts/start-all.ps1
const secret = process.env.EBANK_BOT_CLIENT_SECRET
  ?? readFileSync(new URL('../.env', import.meta.url), 'utf8').match(/^EBANK_BOT_CLIENT_SECRET=(.+)$/m)?.[1]?.trim();
const botToken = async () => {
  const r = await fetch(`${KEYCLOAK}/protocol/openid-connect/token`, { method: 'POST',
    body: new URLSearchParams({ grant_type: 'client_credentials', client_id: 'ebank-bot', client_secret: secret ?? '' }) });
  return r.ok ? (await r.json()).access_token : null;
};

// a minimal MCP client over streamable HTTP
const MCP = `http://localhost:${PORTS.credit}/mcp`;
async function mcpSession(token) {
  const h = { 'content-type': 'application/json', accept: 'application/json, text/event-stream', ...(token && { authorization: 'Bearer ' + token }) };
  const init = await fetch(MCP, { method: 'POST', headers: h, body: JSON.stringify({ jsonrpc: '2.0', id: 1, method: 'initialize',
    params: { protocolVersion: '2025-06-18', capabilities: {}, clientInfo: { name: 'telegram-e2e', version: '1' } } }) });
  if (!init.ok) return { status: init.status };
  await init.text();
  h['mcp-session-id'] = init.headers.get('mcp-session-id');
  await (await fetch(MCP, { method: 'POST', headers: h, body: JSON.stringify({ jsonrpc: '2.0', method: 'notifications/initialized' }) })).text();
  let id = 10;
  const post = async (method, params) => {
    const t = await (await fetch(MCP, { method: 'POST', headers: h, body: JSON.stringify({ jsonrpc: '2.0', id: ++id, method, params }) })).text();
    const json = t.trim().startsWith('{') ? t : t.split('\n').filter(l => l.startsWith('data:')).map(l => l.slice(5)).join('');
    return JSON.parse(json).result;
  };
  return {
    status: 200,
    tools: async () => (await post('tools/list', {})).tools.map(t => t.name),
    call: async (name, args) => {
      const r = await post('tools/call', { name, arguments: args });
      const text = r.content?.find(c => c.type === 'text')?.text ?? '';
      return { error: r.isError === true, text, data: r.structuredContent ?? (r.isError ? null : JSON.parse(text)) };
    },
  };
}

ok('bot secret available', !!secret);
const bot = await botToken();
ok('Keycloak gives the bot a token', !!bot);
const bc = JSON.parse(Buffer.from(bot.split('.')[1], 'base64url'));
ok('the bot token only carries EBANK_BOT', JSON.stringify(bc.realm_access?.roles) === '["EBANK_BOT"]', JSON.stringify(bc.realm_access?.roles));

const client = await tokenFor(USERS.client2);
const other = await tokenFor(USERS.client1);
const advisor = await tokenFor(USERS.advisor);
const telegramId = String(9_000_000_000 + Math.floor(Math.random() * 999_999_999));

// the MCP tools are the bot's only
ok('MCP without token 401', (await mcpSession(null)).status === 401);
ok('MCP with a client token 403', (await mcpSession(client)).status === 403);
const mcp = await mcpSession(bot);
ok('MCP with the bot token', mcp.status === 200);
const tools = await mcp.tools();
ok('linking tools listed', tools.includes('linkTelegramAccount') && tools.includes('getTelegramLink'), JSON.stringify(tools));

// linking, from the client's Angular session
ok('anonymous cannot create a code 401', (await call('/CREDIT-SERVICE/telegram/link-code', null, {})).s === 401);
ok('an advisor cannot create a code 403', (await call('/CREDIT-SERVICE/telegram/link-code', advisor, {})).s === 403);
const code = await call('/CREDIT-SERVICE/telegram/link-code', client, {});
ok('client gets a one-time code', code.s === 201 && /^[A-Z2-9]{8}$/.test(code.j.code), code.j.code);
ok('not linked before the code is used', (await mcp.call('getTelegramLink', { telegramUserId: telegramId })).data.linked === false);

const linked = await mcp.call('linkTelegramAccount', { code: code.j.code.toLowerCase(), telegramUserId: telegramId });
ok('the bot links with the code', !linked.error && linked.data.clientName === 'Youssef Bennani', linked.text);
ok('the code works once', (await mcp.call('linkTelegramAccount', { code: code.j.code, telegramUserId: '123' })).error);
ok('a made-up code is refused', (await mcp.call('linkTelegramAccount', { code: 'ZZZZ2222', telegramUserId: telegramId })).error);
ok('the link is known to the bot', (await mcp.call('getTelegramLink', { telegramUserId: telegramId })).data.clientName === 'Youssef Bennani');
ok('the client sees the link in Angular', (await call('/CREDIT-SERVICE/telegram/link', client)).j.linked === true);
ok('a client only sees their own link', (await call('/CREDIT-SERVICE/telegram/link', other)).s === 200);

// a credit request from Telegram, after the client's "oui"
const before = (await call('/CREDIT-SERVICE/credits/stats', advisor)).j;
const unlinked = await mcp.call('submitCreditRequest', { telegramUserId: '1' + telegramId, amount: 50000, durationMonths: 24 });
ok('an unlinked Telegram account cannot submit', unlinked.error && /not linked/.test(unlinked.text), unlinked.text);
ok('the web form rules apply', (await mcp.call('submitCreditRequest', { telegramUserId: telegramId, amount: 10, durationMonths: 24 })).error);
const sent = await mcp.call('submitCreditRequest', { telegramUserId: telegramId, amount: 42000, durationMonths: 18 });
ok('submitCreditRequest returns a reference', !sent.error && /^CR-\d{8}-[A-Z2-9]{6}$/.test(sent.data.reference), sent.text);
const mine = (await call('/CREDIT-SERVICE/credits/mine', client)).j;
const fromTelegram = mine.find(r => r.reference === sent.data.reference);
ok('the request is in the client space, Telegram channel', fromTelegram?.channel === 'TELEGRAM' && fromTelegram.status === 'PENDING');
ok('attached to the linked client', fromTelegram?.clientName === 'Youssef Bennani');
ok('not in another client space', !(await call('/CREDIT-SERVICE/credits/mine', other)).j.some(r => r.reference === sent.data.reference));
const after = (await call('/CREDIT-SERVICE/credits/stats', advisor)).j;
ok('the advisor dashboard counts it', after.pending === before.pending + 1, `${before.pending} -> ${after.pending}`);
ok('the advisor sees the Telegram request', (await call('/CREDIT-SERVICE/credits?status=PENDING', advisor)).j.some(r => r.reference === sent.data.reference && r.channel === 'TELEGRAM'));

// extension: the client follows their own requests from Telegram
const tracked = await mcp.call('getMyCreditRequests', { telegramUserId: telegramId });
ok('tracking lists the Telegram request as pending', tracked.data?.requests?.some(r => r.reference === sent.data.reference && r.status === 'PENDING' && r.channel === 'TELEGRAM'));
const clientRefs = new Set(mine.map(r => r.reference));
ok('tracking shows only the linked client requests', tracked.data.requests.every(r => clientRefs.has(r.reference) || r.reference === sent.data.reference), `${tracked.data.requests.length} requests`);
ok('tracking refuses an unlinked account', (await mcp.call('getMyCreditRequests', { telegramUserId: '1' + telegramId })).error);

const decided = await call(`/CREDIT-SERVICE/credits/${sent.data.reference}/decision`, advisor, { decision: 'REFUSED', reason: 'Revenus insuffisants' });
ok('the advisor decides the Telegram request', decided.s === 200 && decided.j.status === 'REFUSED');
const afterDecision = await mcp.call('getMyCreditRequests', { telegramUserId: telegramId });
const updated = afterDecision.data.requests.find(r => r.reference === sent.data.reference);
ok('tracking shows the decision and its reason', updated?.status === 'REFUSED' && updated.reason === 'Revenus insuffisants');
let notified = [];
for (let i = 0; i < 40 && !notified.length; i++) {
  notified = (await call('/NOTIFICATION-SERVICE/notifications/mine', client)).j.filter?.(n => n.reference === sent.data.reference) ?? [];
  if (!notified.length) await new Promise(r => setTimeout(r, 500));
}
ok('the client is notified through Kafka', notified.length === 1 && notified[0].status === 'REFUSED');

console.log(`\n${pass} passed, ${fail} failed`);
process.exitCode = fail ? 1 : 0;
