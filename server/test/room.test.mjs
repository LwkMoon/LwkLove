// Runs against `npm run dev`. Two phones, one room.
import assert from 'node:assert/strict';
import { randomBytes } from 'node:crypto';
// Node's own WebSocket doesn't report every close code.
import WebSocket from 'ws';

const BASE = process.env.LOVE_URL ?? 'ws://127.0.0.1:8787';
const rnd = () => randomBytes(24).toString('base64url');
const wait = ms => new Promise(r => setTimeout(r, ms));

function phone(room, auth, member = rnd(), key = rnd(), create = false) {
  const headers = { 'X-Love-Auth': auth, 'X-Love-Member': member, 'X-Love-Key': key, ...(create ? { 'X-Love-Create': '1' } : {}) };
  const ws = new WebSocket(`${BASE}/v1/room/${room}`, { headers });
  const got = [], waiting = [];
  let closed;
  ws.onmessage = e => { got.push(JSON.parse(e.data)); waiting.splice(0).forEach(f => f()); };
  // The close message is what the app reacts to. The connection under it can linger for a few seconds.
  ws.on('open', () => ws._receiver.on('conclude', code => { closed = code; waiting.splice(0).forEach(f => f()); }));
  ws.onerror = e => got.push({ t: 'socket-error', e: e.message });
  const until = async (f, what) => {
    const end = Date.now() + 5000;
    for (;;) {
      const r = f();
      if (r) return r;
      if (Date.now() > end) throw new Error(`timed out: ${what}; got ${JSON.stringify(got).slice(0, 300)}`);
      await Promise.race([new Promise(r => waiting.push(r)), wait(200)]);
    }
  };
  return {
    member, key, got,
    send: o => ws.send(JSON.stringify(o)),
    next: (t, n = 1) => until(() => { const l = got.filter(m => m.t === t); return l.length >= n && l[n - 1]; }, `${t} #${n}`),
    closed: () => until(() => closed, 'close'),
    close: () => ws.close(),
  };
}

const tests = {
  async 'live strokes reach the partner and are not stored'() {
    const [r, k] = [rnd(), rnd()], a = phone(r, k, undefined, undefined, true);
    assert.equal((await a.next('hi')).paired, false);
    const b = phone(r, k);
    assert.deepEqual(await b.next('hi'), { t: 'hi', paired: true, here: true, n: 0 });
    assert.equal((await a.next('here')).on, true);
    a.send({ t: 'live', d: 'abc' });
    assert.equal((await b.next('live')).d, 'abc');
    b.close();
    assert.equal((await a.next('here', 2)).on, false);
    a.send({ t: 'live', d: 'lost' });
    const b2 = phone(r, k, b.member, b.key);
    await b2.next('hi'); await wait(150);
    assert.equal(b2.got.filter(m => m.t === 'live').length, 0);
    a.close(); b2.close();
  },
  async 'messages wait for an offline partner and go once confirmed'() {
    const [r, k] = [rnd(), rnd()], a = phone(r, k, undefined, undefined, true);
    await a.next('hi');
    for (const id of ['msg-0001', 'msg-0002', 'msg-0002']) a.send({ t: 'put', id, d: id });
    await a.next('ok', 3);
    const b = phone(r, k);
    const second = await b.next('msg', 2);
    await wait(100);
    assert.equal(b.got.filter(m => m.t === 'msg').length, 2, 'a repeat must not arrive twice');
    b.send({ t: 'ack', s: second.s - 1 }); await wait(150); b.close(); await wait(100);
    const b2 = phone(r, k, b.member, b.key);
    assert.equal((await b2.next('msg')).id, 'msg-0002', 'unconfirmed messages come again');
    b2.send({ t: 'ack', s: second.s }); await wait(150); b2.close(); await wait(100);
    const b3 = phone(r, k, b.member, b.key);
    await b3.next('hi'); await wait(150);
    assert.equal(b3.got.filter(m => m.t === 'msg').length, 0);
    a.close(); b3.close();
  },
  async 'strangers stay out'() {
    const [r, k] = [rnd(), rnd()];
    assert.equal(await phone(r, k).closed(), 4040, 'only the inviter can open a room');
    const a = phone(r, k, undefined, undefined, true); await a.next('hi');
    assert.equal(await phone(r, rnd()).closed(), 4003, 'wrong room key');
    const b = phone(r, k); await b.next('hi');
    assert.equal(await phone(r, k).closed(), 4009, 'a third person');
    assert.equal(await phone(r, k, a.member, rnd()).closed(), 4003, 'pretending to be a member');
    a.close(); b.close();
  },
  async 'a photo sized message goes through and too big is refused'() {
    const [r, k] = [rnd(), rnd()], a = phone(r, k, undefined, undefined, true); await a.next('hi');
    const b = phone(r, k); await b.next('hi');
    const d = 'x'.repeat(900_000);
    a.send({ t: 'put', id: 'photo-01', d });
    assert.equal((await b.next('msg')).d.length, d.length);
    a.send({ t: 'put', id: 'photo-02', d: 'x'.repeat(1_400_100) });
    assert.equal((await a.next('err')).e, 'bad-put');
    a.close(); b.close();
  },
  async 'leaving wipes the room for both'() {
    const [r, k] = [rnd(), rnd()], a = phone(r, k, undefined, undefined, true); await a.next('hi');
    const b = phone(r, k); await b.next('hi');
    a.send({ t: 'put', id: 'msg-0009', d: 'x' }); await a.next('ok');
    a.send({ t: 'leave' });
    await b.next('closed');
    assert.equal(await b.closed(), 4004);
    assert.equal(await phone(r, k, b.member, b.key).closed(), 4004, 'the partner learns about it later too');
    assert.equal(await phone(r, k, undefined, undefined, true).closed(), 4004, 'a closed room stays closed');
  },
  async 'a new connection replaces the old one without looking offline'() {
    const [r, k] = [rnd(), rnd()], a = phone(r, k, undefined, undefined, true); await a.next('hi');
    const b = phone(r, k); await b.next('hi');
    const b2 = phone(r, k, b.member, b.key); await b2.next('hi');
    assert.equal(await b.closed(), 4001); await wait(200);
    assert.equal(a.got.filter(m => m.t === 'here').at(-1).on, true);
    a.close(); b2.close();
  },
};

// Independent rooms, so they can run together.
const results = await Promise.allSettled(Object.values(tests).map(f => f()));
results.forEach((r, i) => console.log(r.status === 'fulfilled' ? 'ok  ' : 'FAIL', Object.keys(tests)[i], r.reason?.message ?? ''));
process.exit(results.some(r => r.status === 'rejected') ? 1 : 0);
