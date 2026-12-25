import { DurableObject } from 'cloudflare:workers';
import type { Env } from './index';
import { sendWake } from './push';

/**
 * One room per couple. It never holds a key, so everything in `d` is opaque to it.
 *
 * live: passed straight to the other phone, never stored.
 * put:  kept until the other phone confirms it, then deleted.
 */

const DAY = 86_400_000;
const LIVE_MAX = 16 * 1024;
const PUT_MAX = 1_400_000;
const PENDING_MAX = 1000;
const PENDING_BYTES = 60_000_000;
const KEEP_PENDING = 60 * DAY;
const KEEP_IDLE = 365 * DAY;

type In =
  | { t: 'live'; d: string }
  | { t: 'put'; id: string; d: string; n?: 1 }
  | { t: 'ack'; s: number }
  | { t: 'token'; v: string }
  | { t: 'leave' };

type Bucket = { left: number; at: number };

export class Room extends DurableObject<Env> {
  private sql = this.ctx.storage.sql;
  private buckets = new Map<string, Bucket>();

  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    ctx.blockConcurrencyWhile(async () => this.tables());
  }

  private tables() {
    this.sql.exec(`
      CREATE TABLE IF NOT EXISTS meta (k TEXT PRIMARY KEY, v TEXT NOT NULL);
      CREATE TABLE IF NOT EXISTS members (id TEXT PRIMARY KEY, key TEXT NOT NULL, seen INTEGER NOT NULL, token TEXT);
      CREATE TABLE IF NOT EXISTS box (
        s INTEGER PRIMARY KEY AUTOINCREMENT, id TEXT NOT NULL UNIQUE,
        sender TEXT NOT NULL, at INTEGER NOT NULL, d TEXT NOT NULL);
    `);
  }

  private meta(k: string): string | undefined {
    return this.sql.exec<{ v: string }>('SELECT v FROM meta WHERE k = ?', k).toArray()[0]?.v;
  }

  async fetch(req: Request): Promise<Response> {
    const auth = req.headers.get('X-Love-Auth') ?? '';
    const member = req.headers.get('X-Love-Member') ?? '';
    const key = req.headers.get('X-Love-Key') ?? '';
    const create = req.headers.get('X-Love-Create') === '1';
    const ok = (s: string) => /^[A-Za-z0-9_-]{16,64}$/.test(s);
    if (!ok(auth) || !ok(member) || !ok(key)) return new Response('Bad headers', { status: 400 });

    const [authHash, keyHash] = await Promise.all([sha(auth), sha(key)]);

    if (this.meta('closed')) return this.refuse(4004, 'closed');
    const known = this.meta('auth');
    if (!known) {
      if (!create) return this.refuse(4040, 'no-room');
      this.sql.exec('INSERT INTO meta (k, v) VALUES (?, ?)', 'auth', authHash);
      await this.ctx.storage.setAlarm(Date.now() + DAY);
    } else if (!same(known, authHash)) return this.refuse(4003, 'wrong-key');

    const members = this.sql.exec<{ id: string; key: string }>('SELECT id, key FROM members').toArray();
    const me = members.find(m => m.id === member);
    if (me) {
      if (!same(me.key, keyHash)) return this.refuse(4003, 'wrong-key');
      this.sql.exec('UPDATE members SET seen = ? WHERE id = ?', Date.now(), member);
    } else {
      if (members.length >= 2) return this.refuse(4009, 'full');
      this.sql.exec('INSERT INTO members (id, key, seen) VALUES (?, ?, ?)', member, keyHash, Date.now());
    }

    const { 0: client, 1: server } = new WebSocketPair();
    for (const old of this.ctx.getWebSockets(member)) old.close(4001, 'replaced');
    this.ctx.acceptWebSocket(server, [member]);
    server.serializeAttachment(member);

    const partner = members.find(m => m.id !== member)?.id;
    const n = this.sql.exec<{ n: number }>('SELECT COUNT(*) n FROM box WHERE sender != ?', member).one().n;
    send(server, { t: 'hi', paired: !!partner, here: !!partner && this.online(partner), n });
    for (const r of this.sql.exec<{ s: number; id: string; at: number; d: string }>(
      'SELECT s, id, at, d FROM box WHERE sender != ? ORDER BY s', member))
      send(server, { t: 'msg', s: r.s, id: r.id, at: r.at, d: r.d });
    this.toPartner(member, { t: 'here', on: true });

    return new Response(null, { status: 101, webSocket: client });
  }

  async webSocketMessage(ws: WebSocket, raw: string | ArrayBuffer) {
    const me = ws.deserializeAttachment() as string;
    if (typeof raw !== 'string' || raw.length > PUT_MAX + 200) return ws.close(4000, 'too-big');
    if (!this.allow(me)) return void send(ws, { t: 'err', e: 'slow' });

    let m: In;
    try { m = JSON.parse(raw); } catch { return ws.close(4000, 'bad-json'); }

    switch (m.t) {
      case 'live':
        if (typeof m.d === 'string' && m.d.length <= LIVE_MAX) this.toPartner(me, { t: 'live', d: m.d });
        return;

      case 'put': {
        if (typeof m.d !== 'string' || m.d.length > PUT_MAX || !/^[A-Za-z0-9_-]{8,64}$/.test(m.id ?? ''))
          return void send(ws, { t: 'err', e: 'bad-put', id: String(m.id) });
        const p = this.sql.exec<{ n: number; b: number }>(
          'SELECT COUNT(*) n, COALESCE(SUM(LENGTH(d)), 0) b FROM box WHERE sender = ?', me).one();
        if (p.n >= PENDING_MAX || p.b + m.d.length > PENDING_BYTES) return void send(ws, { t: 'err', e: 'full', id: m.id });

        const at = Date.now();
        // A phone that lost its connection sends the same id again, so repeats are confirmed and ignored.
        const row = this.sql.exec<{ s: number }>(
          'INSERT INTO box (id, sender, at, d) VALUES (?, ?, ?, ?) ON CONFLICT (id) DO NOTHING RETURNING s',
          m.id, me, at, m.d).toArray()[0];
        send(ws, { t: 'ok', id: m.id });
        if (!row) return;
        const delivered = this.toPartner(me, { t: 'msg', s: row.s, id: m.id, at, d: m.d });
        if (!delivered && m.n) await this.wake(me);
        return;
      }

      case 'ack':
        if (Number.isInteger(m.s)) this.sql.exec('DELETE FROM box WHERE sender != ? AND s <= ?', me, m.s);
        return;

      case 'token':
        if (typeof m.v === 'string' && m.v.length < 4096)
          this.sql.exec('UPDATE members SET token = ? WHERE id = ?', m.v || null, me);
        return;

      case 'leave': {
        this.toPartner(me, { t: 'closed' });
        await this.wake(me);
        await this.wipe();
        for (const s of this.ctx.getWebSockets()) s.close(4004, 'closed');
        return;
      }
    }
  }

  async webSocketClose(ws: WebSocket, code: number, reason: string) {
    this.gone(ws);
    // These codes are reserved and can't be sent back.
    try { ws.close([1004, 1005, 1006, 1015].includes(code) ? 1000 : code, reason); } catch { /* already closed */ }
  }

  async webSocketError(ws: WebSocket) { this.gone(ws); }

  async alarm() {
    const now = Date.now();
    if (this.meta('closed')) return;
    const last = this.sql.exec<{ s: number | null }>('SELECT MAX(seen) s FROM members').one().s ?? 0;
    if (now - last > KEEP_IDLE) { await this.ctx.storage.deleteAll(); return; }
    this.sql.exec('DELETE FROM box WHERE at < ?', now - KEEP_PENDING);
    await this.ctx.storage.setAlarm(now + DAY);
  }

  /** Deletes everything, leaving only a mark so the other phone learns that the room was closed. */
  private async wipe() {
    this.sql.exec("DELETE FROM box; DELETE FROM members; DELETE FROM meta; INSERT INTO meta (k, v) VALUES ('closed', '1');");
    await this.ctx.storage.deleteAlarm();
  }

  private gone(ws: WebSocket) {
    const me = ws.deserializeAttachment() as string;
    const still = this.ctx.getWebSockets(me).some(s => s !== ws && s.readyState === WebSocket.OPEN);
    if (still || this.meta('closed')) return;
    this.sql.exec('UPDATE members SET seen = ? WHERE id = ?', Date.now(), me);
    this.toPartner(me, { t: 'here', on: false });
  }

  private online(member: string) {
    return this.ctx.getWebSockets(member).some(s => s.readyState === WebSocket.OPEN);
  }

  private toPartner(me: string, o: object): boolean {
    let sent = false;
    for (const s of this.ctx.getWebSockets())
      if (s.deserializeAttachment() !== me && s.readyState === WebSocket.OPEN) sent = send(s, o) || sent;
    return sent;
  }

  private async wake(me: string) {
    const token = this.sql.exec<{ token: string | null }>('SELECT token FROM members WHERE id != ?', me).toArray()[0]?.token;
    if (!token || !this.env.FCM_SERVICE_ACCOUNT) return;
    const r = await sendWake(this.env.FCM_SERVICE_ACCOUNT, token).catch(() => 'failed' as const);
    if (r === 'gone') this.sql.exec('UPDATE members SET token = NULL WHERE token = ?', token);
  }

  /** 60 messages a second with short bursts. Drawing sends about 25. */
  private allow(me: string): boolean {
    const now = Date.now(), b = this.buckets.get(me) ?? { left: 240, at: now };
    b.left = Math.min(240, b.left + ((now - b.at) / 1000) * 60);
    b.at = now;
    this.buckets.set(me, b);
    if (b.left < 1) return false;
    b.left -= 1;
    return true;
  }

  /** Accepts, then closes with a code, because phones can't read the reason of a refused upgrade reliably. */
  private refuse(code: number, reason: string): Response {
    const { 0: client, 1: server } = new WebSocketPair();
    server.accept();
    server.close(code, reason);
    return new Response(null, { status: 101, webSocket: client });
  }
}

function send(ws: WebSocket, o: object): boolean {
  try { ws.send(JSON.stringify(o)); return true; } catch { return false; }
}

async function sha(s: string): Promise<string> {
  const h = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(s)));
  return [...h].map(b => b.toString(16).padStart(2, '0')).join('');
}

function same(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let x = 0;
  for (let i = 0; i < a.length; i++) x |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return x === 0;
}
