/**
 * Wakes the other phone through Firebase. The push is empty: the phone connects, fetches and
 * decrypts the message itself, so Google never sees what was sent.
 */
interface Account { project_id: string; client_email: string; private_key: string; token_uri?: string }

let cached: { token: string; until: number } | undefined;

const b64url = (b: ArrayBuffer | string) => {
  const bytes = typeof b === 'string' ? new TextEncoder().encode(b) : new Uint8Array(b);
  let s = '';
  for (const x of bytes) s += String.fromCharCode(x);
  return btoa(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
};

async function accessToken(a: Account): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  if (cached && cached.until > now + 60) return cached.token;
  const aud = a.token_uri ?? 'https://oauth2.googleapis.com/token';
  const body = b64url(JSON.stringify({ alg: 'RS256', typ: 'JWT' })) + '.' + b64url(JSON.stringify({
    iss: a.client_email, scope: 'https://www.googleapis.com/auth/firebase.messaging', aud, iat: now, exp: now + 3600,
  }));
  const der = Uint8Array.from(atob(a.private_key.replace(/-----[^-]+-----|\s/g, '')), c => c.charCodeAt(0));
  const key = await crypto.subtle.importKey('pkcs8', der, { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false, ['sign']);
  const sig = b64url(await crypto.subtle.sign('RSASSA-PKCS1-v1_5', key, new TextEncoder().encode(body)));
  const r = await fetch(aud, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: `grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=${body}.${sig}`,
  });
  if (!r.ok) throw new Error(`token ${r.status}`);
  const j = await r.json<{ access_token: string; expires_in: number }>();
  cached = { token: j.access_token, until: now + j.expires_in };
  return j.access_token;
}

export async function sendWake(account: string, token: string): Promise<'sent' | 'gone' | 'failed'> {
  const a = JSON.parse(account) as Account;
  const r = await fetch(`https://fcm.googleapis.com/v1/projects/${a.project_id}/messages:send`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${await accessToken(a)}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ message: { token, data: { wake: '1' }, android: { priority: 'HIGH', ttl: '86400s', collapse_key: 'wake' } } }),
  });
  if (r.ok) return 'sent';
  return r.status === 404 ? 'gone' : 'failed';
}
