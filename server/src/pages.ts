/** The secret sits after the # in the link, and browsers never send that part to a server. */
export function invitePage(): Response {
  const html = `<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width">
<meta name="robots" content="noindex"><meta name="referrer" content="no-referrer"><title>You have an invite on LwkLove</title>
<style>*{box-sizing:border-box}body{margin:0;min-height:100vh;display:flex;flex-direction:column;background:#050507;color:#f6eada;font:17px/1.5 system-ui,sans-serif;text-align:center}
svg{display:block;width:100%;height:min(58vh,520px)}main{padding:0 24px 40px;max-width:400px;margin:0 auto}
h1{font:300 34px/1.15 Georgia,serif;margin:20px 0 12px}p{margin:0;color:#b9ac9e}
a{display:block;margin-top:28px;padding:17px;border-radius:30px;background:#f2b469;color:#1e1206;font-weight:600;text-decoration:none}
.q{margin-top:12px;background:none;border:1px solid #3b3028;color:#f6eada}#s{animation:s 4s ease-in-out infinite}@keyframes s{0%{stroke-dashoffset:4}45%,100%{stroke-dashoffset:-100}}@media(prefers-reduced-motion:reduce){#s{display:none}}</style>
<svg viewBox="0 0 400 420" preserveAspectRatio="xMidYMax slice" aria-hidden="true"><defs>
<linearGradient id="k" x2="0" y2="1"><stop stop-color="#070910"/><stop offset=".55" stop-color="#1b1922"/><stop offset=".86" stop-color="#7e452c"/></linearGradient>
<radialGradient id="g"><stop stop-color="#e8893a" stop-opacity=".8"/><stop offset=".45" stop-color="#e8893a" stop-opacity=".22"/><stop offset="1" stop-color="#e8893a" stop-opacity="0"/></radialGradient>
<linearGradient id="f" x2="0" y2="1"><stop stop-color="#050507" stop-opacity="0"/><stop offset="1" stop-color="#050507"/></linearGradient></defs>
<path fill="url(#k)" d="M-400 0h1200v420h-1200z"/>
<g fill="#fff0de"><circle cx="42" cy="60" r="1"/><circle cx="96" cy="124" r=".7"/><circle cx="150" cy="42" r=".8"/><circle cx="203" cy="96" r="1.1"/><circle cx="262" cy="52" r=".7"/><circle cx="318" cy="118" r=".9"/><circle cx="362" cy="66" r=".7"/><circle cx="286" cy="160" r=".6"/><circle cx="66" cy="182" r=".6"/><circle cx="-60" cy="90" r=".9"/><circle cx="460" cy="130" r=".9"/></g>
<path fill="#2a1a15" d="M-400 420V352h340v-14h26v10h30v-22h18v26h22v-34h20v20h26v-12h16v24h30v-42h14v36h24v-18h22v26h28v-30h20v14h18v-26h16v38h26v-16h24v20h30v-30h18v24h26v12h340v68z"/>
<path fill="#050507" d="M-400 420V378h360v-10h34v8h26v-18h30v22h24v-12h38v16h22v-24h28v14h34v10h26v-20h22v12h36v-16h26v22h30v-14h34v10h330v42z"/>
<path fill="#ffbe70" opacity=".8" d="M34 372h2v3h-2zM72 384h2v3h-2zM118 380h2v3h-2zM166 376h2v3h-2zM214 384h2v3h-2zM252 378h2v3h-2zM300 374h2v3h-2zM346 384h2v3h-2z"/>
<path fill="url(#f)" d="M-400 380h1200v40h-1200z"/>
<path id="r" fill="none" stroke="#f4c488" stroke-width="1.2" d="M90 262Q200 142 310 262"/>
<path id="s" fill="none" stroke="#fff1dc" stroke-width="3" stroke-linecap="round" pathLength="100" stroke-dasharray="4 200" stroke-dashoffset="4" d="M90 262Q200 142 310 262"/>
<circle cx="90" cy="262" r="26" fill="url(#g)"/><circle cx="310" cy="262" r="26" fill="url(#g)"/><circle cx="90" cy="262" r="4.5" fill="#fff1dc"/><circle cx="310" cy="262" r="4.5" fill="#fff1dc"/></svg>
<main><h1>Someone saved you a place under their sky</h1><p id="p">New here? Get LwkLove, install it, then come back to this page and open your invite.</p><a id="a">Open my invite</a><a class="q" href="/get">Get LwkLove for Android</a></main>
<script>var k=location.hash.slice(1);if(/^[A-Za-z0-9_-]{20,}$/.test(k))document.getElementById('a').href='lwklove://join/'+k;
else{document.getElementById('a').remove();document.getElementById('p').textContent='This link is missing its code. Ask your partner to send it again.'}</script></html>`;
  return new Response(html, { headers: {
    'Content-Type': 'text/html;charset=utf-8', 'Cache-Control': 'public, max-age=300',
    'Content-Security-Policy': "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'", 'Referrer-Policy': 'no-referrer',
  } });
}
