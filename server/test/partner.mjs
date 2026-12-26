// A pretend partner for testing with one phone. It speaks the same protocol, with the same encryption.
//   node test/partner.mjs new            starts a room and prints an invite for the phone
//   node test/partner.mjs join <invite>  joins the room the phone made
//   node test/partner.mjs                carries on with the last one
// While it runs: curl localhost:8790/<tap|thumb|heart|goodnight|morning|mood|photo|answer|letter|open|profile|four|picks|watch|play|pause|offline|online|state|leave>
import { createCipheriv, createDecipheriv, createHmac, randomBytes } from 'node:crypto';
import { createServer } from 'node:http';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import WebSocket from 'ws';

const SERVER = process.env.LOVE_URL ?? 'https://lwklove.lwk4662.workers.dev';
const FILE = `${tmpdir()}/lwklove-partner.json`;
const b64 = b => Buffer.from(b).toString('base64url');
const hmac = (k, d) => createHmac('sha256', k).update(d).digest();
const wait = ms => new Promise(r => setTimeout(r, ms));
const t0 = Date.now(), log = (...a) => console.log(((Date.now() - t0) / 1000).toFixed(1).padStart(6), ...a);

const [mode, text] = process.argv.slice(2);
let me;
if (mode === 'new') me = { secret: b64(randomBytes(24)), member: b64(randomBytes(16)), key: b64(randomBytes(16)), create: true };
else if (mode === 'join') {
  const code = /([A-Za-z0-9_-]{32})(?![A-Za-z0-9_-])\s*$/.exec(text ?? '')?.[1];
  if (!code) throw new Error('no invite in that text');
  me = { secret: code, member: b64(randomBytes(16)), key: b64(randomBytes(16)), create: false };
} else if (existsSync(FILE)) me = JSON.parse(readFileSync(FILE, 'utf8'));
else throw new Error('use: new, or join <invite>');
const fresh = !!mode;
writeFileSync(FILE, JSON.stringify(me));

const prk = hmac('LwkLove v1', Buffer.from(me.secret, 'base64url'));
const expand = (info, n) => hmac(prk, Buffer.concat([Buffer.from(info), Buffer.from([1])])).subarray(0, n);
const room = b64(expand('room', 24)), auth = b64(expand('auth', 24)), key = expand('messages', 32);
const seal = (o, about) => {
  const iv = randomBytes(12), c = createCipheriv('aes-256-gcm', key, iv).setAAD(Buffer.from(`${room}/${about}`));
  return b64(Buffer.concat([iv, c.update(JSON.stringify(o)), c.final(), c.getAuthTag()]));
};
const open = (s, about) => {
  const b = Buffer.from(s, 'base64url'), d = createDecipheriv('aes-256-gcm', key, b.subarray(0, 12)).setAAD(Buffer.from(`${room}/${about}`));
  d.setAuthTag(b.subarray(-16));
  return JSON.parse(Buffer.concat([d.update(b.subarray(12, -16)), d.final()]));
};

let ws, wanted = true, four = null, clock = 0, thumbs = 0, lines = 0, follow = true;
const unsent = new Map(), seen = { events: {}, thumbs: 0, lines: 0, here: false, connected: false };

function connect() {
  ws = new WebSocket(`${SERVER.replace(/^http/, 'ws')}/v1/room/${room}`, { headers: { 'X-Love-Auth': auth, 'X-Love-Member': me.member, 'X-Love-Key': me.key, ...(me.create ? { 'X-Love-Create': '1' } : {}) } });
  ws.on('message', m => got(JSON.parse(m)));
  ws.on('error', e => log('error', e.message));
  ws.on('close', code => { seen.connected = false; log('disconnected', code); if (wanted && code < 4000) setTimeout(connect, 1500); });
}
const raw = o => ws?.readyState === 1 && ws.send(JSON.stringify(o));
const live = o => raw({ t: 'live', d: seal(o, 'live') });
function post(e, notify = true) {
  clock = Math.max(Date.now(), clock + 1);
  const r = { id: b64(randomBytes(12)), from: me.member, at: clock, e };
  const put = { t: 'put', id: r.id, d: seal(r, r.id), ...(notify ? { n: 1 } : {}) };
  unsent.set(r.id, put); raw(put); log('->', e.k);
}

const heart = Array.from({ length: 61 }, (_, i) => i / 60 * 2 * Math.PI).flatMap(t =>
  [5000 + 150 * 16 * Math.sin(t) ** 3, 6200 - 150 * (13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t))].map(Math.round));
const day = () => Math.floor(Date.now() / 86_400_000);

let letter = null;
const profile = () => post({ k: 'me', name: 'Noor', city: 'London', lat: 51.5, lng: -0.12, zone: 'Europe/London', v: 2 }, false);

const actions = {
  profile,
  letter: q => post({ k: 'letter', moment: q.get('moment') ?? 'you miss me', text: 'Look up. It is the same moon.' }),
  open: () => letter && post({ k: 'opened', letter }),
  tap: () => post({ k: 'tap' }),
  async thumb() { for (let i = 0; i < 60; i++) { live({ k: 'thumb', x: 0, y: 0, down: true }); await wait(100); } live({ k: 'thumb', x: 0, y: 0, down: false }); },
  async heart() {
    const stroke = b64(randomBytes(9));
    for (let i = 0; i < heart.length; i += 8) { live({ k: 'line', stroke, color: 0, width: 170, pts: heart.slice(i, i + 8) }); await wait(60); }
    post({ k: 'ink', stroke, color: 0, width: 170, pts: heart }, false); post({ k: 'drew' });
  },
  goodnight: () => post({ k: 'night', asleep: true }),
  morning: () => post({ k: 'night', asleep: false }),
  mood: () => post({ k: 'mood', mood: 'miss', note: 'come home soon' }),
  photo: () => post({ k: 'photo', jpeg: b64(readFileSync(process.env.PHOTO)) }),
  answer: () => post({ k: 'answer', day: day(), text: 'The way you laugh at your own jokes.' }),
  four: () => { four = { id: b64(randomBytes(6)), n: 0, mineFirst: true }; post({ k: 'four', game: four.id }); post({ k: 'drop', game: four.id, col: 3 }); four.n = 1; },
  picks: q => post({ k: 'picks', round: +(q.get('round') ?? 1), picks: [0, 1, 0, 1, 0] }, false),
  watch: () => post({ k: 'watch', video: 'jNQXAC9IVRw' }),
  play: q => live({ k: 'play', video: 'jNQXAC9IVRw', playing: true, ms: +(q.get('ms') ?? 0) }),
  pause: q => live({ k: 'play', video: 'jNQXAC9IVRw', playing: false, ms: +(q.get('ms') ?? 0) }),
  offline: () => { wanted = false; ws.close(); },
  online: () => { wanted = true; connect(); },
  leave: () => raw({ t: 'leave' }),
  state: () => {},
};

async function got(m) {
  if (m.t === 'hi') {
    seen.connected = true; seen.here = m.here; log('connected', m); me.create = false;
    if (fresh && !me.told) { me.told = true; profile(); }
    unsent.forEach(p => raw(p));
  } else if (m.t === 'here') { seen.here = m.on; log('phone', m.on ? 'is here' : 'went away'); }
  else if (m.t === 'ok') unsent.delete(m.id);
  else if (m.t === 'live') {
    const l = open(m.d, 'live');
    if (l.k === 'thumb') {
      seen.thumbs++; if (l.down && !thumbs++) log('<- thumb', l.x, l.y); if (!l.down) { log('<- thumb lifted after', thumbs, 'updates'); thumbs = 0; }
      if (follow) setTimeout(() => live({ ...l, x: l.x + 300 }), 150);
    } else if (l.k === 'line') { seen.lines++; if (!lines++) log('<- drawing live'); }
    else log('<- live', JSON.stringify(l));
  } else if (m.t === 'msg') {
    const r = open(m.d, m.id); raw({ t: 'ack', s: m.s });
    clock = Math.max(clock, r.at); seen.events[r.e.k] = (seen.events[r.e.k] ?? 0) + 1;
    log('<-', r.e.k, JSON.stringify(r.e).slice(0, 140), `${Date.now() - r.at} ms after it happened`);
    if (r.e.k === 'ink') { log('   stroke of', r.e.pts.length / 2, 'points, sent live in', lines, 'pieces'); lines = 0; }
    if (r.e.k === 'letter') letter = r.id;
    if (r.e.k === 'four') four = { id: r.e.game, n: 0 };
    if (r.e.k === 'drop' && four?.id === r.e.game) { await wait(900); post({ k: 'drop', game: four.id, col: (r.e.col + 1) % 7 }); }
  } else log(JSON.stringify(m));
}

createServer(async (q, res) => {
  const u = new URL(q.url, 'http://x'), f = actions[u.pathname.slice(1)];
  if (f) await f(u.searchParams);
  res.end(f ? JSON.stringify({ ...seen, unsent: unsent.size }) + '\n' : 'unknown\n');
}).listen(8790, '127.0.0.1');

if (mode === 'new') console.log('INVITE', `lwklove://join/${me.secret}`);
connect();
