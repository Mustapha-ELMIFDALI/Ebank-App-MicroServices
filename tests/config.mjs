// Addresses of the stack under test. Override them to test another copy of the application.
export const GATEWAY = process.env.GATEWAY_URL ?? 'http://localhost:9999';
export const KEYCLOAK = process.env.KEYCLOAK_URL ?? 'http://localhost:8080/realms/ebank';
export const PORTS = {
  discovery: Number(process.env.DISCOVERY_PORT ?? 8761),
  customer: Number(process.env.CUSTOMER_PORT ?? 8085),
  ebank: Number(process.env.EBANK_PORT ?? 8057),
  bot: Number(process.env.BOT_PORT ?? 8058),
  credit: Number(process.env.CREDIT_PORT ?? 8061),
  notification: Number(process.env.NOTIFICATION_PORT ?? 8062),
  gateway: Number(new URL(GATEWAY).port || 80),
};

// Demo accounts of keycloak/ebank-realm.json
export const USERS = {
  client1: { username: 'client1', password: 'client1-demo' },
  client2: { username: 'client2', password: 'client2-demo' },
  advisor: { username: 'conseiller1', password: 'conseiller1-demo' },
};

// The ebank-tests client accepts a password, the browser client does not
export async function tokenFor({ username, password }) {
  const r = await fetch(`${KEYCLOAK}/protocol/openid-connect/token`, {
    method: 'POST',
    body: new URLSearchParams({ grant_type: 'password', client_id: 'ebank-tests', username, password, scope: 'openid' }),
  });
  if (!r.ok) throw new Error(`Keycloak refused ${username}: ${r.status} ${await r.text()}`);
  return (await r.json()).access_token;
}

export const subjectOf = token => JSON.parse(Buffer.from(token.split('.')[1], 'base64url')).sub;
