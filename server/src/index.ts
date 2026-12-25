import { invitePage } from './pages';
import { Room } from './room';

export { Room };

export interface Env {
  ROOM: DurableObjectNamespace<Room>;
  CONNECTS?: { limit(o: { key: string }): Promise<{ success: boolean }> };
  /** Service account JSON for push. Without it the app falls back to checking every 15 minutes. */
  FCM_SERVICE_ACCOUNT?: string;
}

/** Always the newest version, so invites can offer it to someone who doesn't have the app yet. */
const DOWNLOAD = 'https://github.com/LwkMoon/LwkLove/releases/latest/download/LwkLove.apk';

const ID = /^[A-Za-z0-9_-]{22,64}$/;

export default {
  async fetch(req: Request, env: Env): Promise<Response> {
    const url = new URL(req.url);

    if (url.pathname === '/j') return invitePage();
    if (url.pathname === '/get') return Response.redirect(DOWNLOAD, 302);
    if (url.pathname === '/health') return new Response('ok');

    const m = /^\/v1\/room\/([^/]+)$/.exec(url.pathname);
    if (!m) return new Response('Not found', { status: 404 });
    if (!ID.test(m[1])) return new Response('Bad room', { status: 400 });
    if (req.headers.get('Upgrade') !== 'websocket') return new Response('Expected websocket', { status: 426 });

    if (env.CONNECTS) {
      const key = req.headers.get('CF-Connecting-IP') ?? 'local';
      if (!(await env.CONNECTS.limit({ key })).success) return new Response('Slow down', { status: 429 });
    }
    return env.ROOM.get(env.ROOM.idFromName(m[1])).fetch(req);
  },
} satisfies ExportedHandler<Env>;
