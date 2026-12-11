// Credit requests end to end, through the gateway: node tests/credit.test.mjs
// Needs Keycloak, Kafka and the services (scripts/start-all.ps1). It creates two credit requests.
import { GATEWAY, USERS, tokenFor, subjectOf } from './config.mjs';

let pass = 0, fail = 0;
const ok = (name, value, extra = '') => { value ? pass++ : fail++; console.log(`${value ? 'PASS' : 'FAIL'} ${name} ${extra}`); };
const sleep = ms => new Promise(r => setTimeout(r, ms));
const call = async (path, token, body) => {
  const r = await fetch(GATEWAY + path, { method: body ? 'POST' : 'GET',
    headers: { authorization: 'Bearer ' + token, ...(body && { 'content-type': 'application/json' }) }, body: body && JSON.stringify(body) });
  const t = await r.text();
  let j; try { j = JSON.parse(t); } catch { j = t; }
  return { s: r.status, j };
};
// Kafka and the consumer take a moment: ask again until the answer comes or 20 seconds pass
const eventually = async (read, done) => { for (let i = 0; i < 40; i++) { const value = await read(); if (done(value)) return value; await sleep(500); } return read(); };

const client = await tokenFor(USERS.client1);
const other = await tokenFor(USERS.client2);
const advisor = await tokenFor(USERS.advisor);

// a client submits, the request is theirs and waits for an advisor
const before = (await call('/CREDIT-SERVICE/credits/stats', advisor)).j;
const created = await call('/CREDIT-SERVICE/credits', client, { amount: 50000, durationMonths: 24 });
ok('client submits 201', created.s === 201, created.s);
const ref = created.j.reference;
ok('reference and pending status', /^CR-\d{8}-[A-Z2-9]{6}$/.test(ref) && created.j.status === 'PENDING', ref);
ok('attached to the verified client', created.j.clientId === subjectOf(client) && created.j.channel === 'ANGULAR');
ok('client id in the body is ignored', (await call('/CREDIT-SERVICE/credits', client, { amount: 2000, durationMonths: 12, clientId: subjectOf(other) })).j.clientId === subjectOf(client));
ok('listed in the client space', (await call('/CREDIT-SERVICE/credits/mine', client)).j.some(r => r.reference === ref));
ok('not in another client space', !(await call('/CREDIT-SERVICE/credits/mine', other)).j.some(r => r.reference === ref));

// validation
for (const [name, body] of [['amount too small', { amount: 10, durationMonths: 24 }], ['3 decimals', { amount: 5000.123, durationMonths: 24 }],
  ['duration too long', { amount: 5000, durationMonths: 400 }], ['missing duration', { amount: 5000 }], ['text amount', { amount: 'lots', durationMonths: 12 }]])
  ok(`400 ${name}`, (await call('/CREDIT-SERVICE/credits', client, body)).s === 400);

// rights, enforced by the API
ok('another client cannot read it 403', (await call(`/CREDIT-SERVICE/credits/${ref}`, other)).s === 403);
ok('the owner reads it', (await call(`/CREDIT-SERVICE/credits/${ref}`, client)).s === 200);
ok('client cannot open the dashboard 403', (await call('/CREDIT-SERVICE/credits/stats', client)).s === 403);
ok('client cannot list every request 403', (await call('/CREDIT-SERVICE/credits', client)).s === 403);
ok('client cannot decide 403', (await call(`/CREDIT-SERVICE/credits/${ref}/decision`, client, { decision: 'ACCEPTED', reason: 'me' })).s === 403);
ok('advisor cannot submit 403', (await call('/CREDIT-SERVICE/credits', advisor, { amount: 5000, durationMonths: 12 })).s === 403);
ok('advisor reads it', (await call(`/CREDIT-SERVICE/credits/${ref}`, advisor)).s === 200);
ok('advisor sees it', (await call('/CREDIT-SERVICE/credits?status=PENDING', advisor)).j.some(r => r.reference === ref));
ok('reason required 400', (await call(`/CREDIT-SERVICE/credits/${ref}/decision`, advisor, { decision: 'REFUSED', reason: ' ' })).s === 400);

const pending = (await call('/CREDIT-SERVICE/credits/stats', advisor)).j;
ok('dashboard counts the new requests', pending.pending === before.pending + 2, `${before.pending} -> ${pending.pending}`);

// decision, once
const decided = await call(`/CREDIT-SERVICE/credits/${ref}/decision`, advisor, { decision: 'REFUSED', reason: 'Revenus insuffisants' });
ok('advisor refuses', decided.s === 200 && decided.j.status === 'REFUSED' && decided.j.decidedAt, decided.s);
ok('second decision 409', (await call(`/CREDIT-SERVICE/credits/${ref}/decision`, advisor, { decision: 'ACCEPTED', reason: 'Finalement oui' })).s === 409);
ok('the first decision stays', (await call(`/CREDIT-SERVICE/credits/${ref}`, client)).j.status === 'REFUSED');
const after = (await call('/CREDIT-SERVICE/credits/stats', advisor)).j;
ok('dashboard updated', after.refused === before.refused + 1 && after.pending === pending.pending - 1 && after.averageDecisionSeconds !== null,
  JSON.stringify(after));
const today = new Date().toISOString().slice(0, 10);
ok('period filter', (await call(`/CREDIT-SERVICE/credits/stats?from=2000-01-01&to=2000-01-31`, advisor)).j.total === 0
  && (await call(`/CREDIT-SERVICE/credits?from=${today}&to=${today}`, advisor)).j.some(r => r.reference === ref));
ok('inverted period 400', (await call('/CREDIT-SERVICE/credits/stats?from=2026-12-31&to=2026-12-01', advisor)).s === 400);

// Kafka: the decision becomes one notification for this client only
const mine = () => call('/NOTIFICATION-SERVICE/notifications/mine', client).then(r => r.j.filter(n => n.reference === ref));
const first = await eventually(mine, list => list.length > 0);
ok('client notified through Kafka', first.length === 1 && first[0].status === 'REFUSED' && first[0].reason === 'Revenus insuffisants', JSON.stringify(first));
ok('other client not notified', !(await call('/NOTIFICATION-SERVICE/notifications/mine', other)).j.some(n => n.reference === ref));
ok('advisor has no notification list 403', (await call('/NOTIFICATION-SERVICE/notifications/mine', advisor)).s === 403);

// the same event again: still one notification
const replay = await call(`/CREDIT-SERVICE/credits/${ref}/events/replay`, advisor, {});
ok('event sent again', replay.s === 202 && replay.j.eventId === first[0].eventId, replay.j.eventId);
await sleep(4000);
ok('no duplicate after the replay', (await mine()).length === 1);
ok('client cannot replay 403', (await call(`/CREDIT-SERVICE/credits/${ref}/events/replay`, client, {})).s === 403);

const seen = await call(`/NOTIFICATION-SERVICE/notifications/${first[0].id}/seen`, other, {});
ok("cannot mark another client's notification", seen.s === 404, seen.s);
ok('marks own notification as read', (await call(`/NOTIFICATION-SERVICE/notifications/${first[0].id}/seen`, client, {})).j.seen === true);

console.log(`\n${pass} passed, ${fail} failed`);
process.exitCode = fail ? 1 : 0;
