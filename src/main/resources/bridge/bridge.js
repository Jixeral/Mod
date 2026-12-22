// Started automatically by the mod:  node bridge.js <tiktok_username>
const net = require('net');
let sock = null;
function connectMod() {
  sock = net.connect(8765, '127.0.0.1');
  sock.on('connect', () => console.log('[bridge] linked to mod'));
  sock.on('error', () => {});
  sock.on('close', () => { sock = null; setTimeout(connectMod, 2000); });
}
connectMod();
const send = o => { if (sock && sock.writable) sock.write(JSON.stringify(o) + '\n'); };

const user = process.argv[2];
if (!user) { console.log('[bridge] failed: no username'); process.exit(1); }

const short = e => {
  let m;
  try { m = (e && (e.message || e.msg)) || (typeof e === 'string' ? e : JSON.stringify(e)); } catch (_) { m = String(e); }
  m = String(m);
  m = m.length > 140 ? m.slice(0, 140) + '...' : m;
  if (/40[13]|429/.test(m)) m += ' | Get a free key at eulerstream.com, then type /tiktok key YOURKEY';
  return m;
};
process.on('uncaughtException', e => console.log('[bridge] failed: ' + short(e)));
process.on('unhandledRejection', e => console.log('[bridge] failed: ' + short(e)));

const lib = require('tiktok-live-connector');
const Conn = lib.TikTokLiveConnection || lib.WebcastPushConnection;
const key = process.env.TIKTOK_SIGN_KEY;
if (key && lib.SignConfig) lib.SignConfig.apiKey = key;
const tiktok = new Conn(user, key ? { signApiKey: key } : {});
console.log('[bridge] library: ' + (lib.TikTokLiveConnection ? 'v2' : 'v1 (OUTDATED)'));

let fails = 0;
function start() {
  tiktok.connect()
    .then(() => { fails = 0; console.log('[bridge] connected to TikTok live'); })
    .catch(e => {
      fails++;
      if (fails === 1 || fails % 6 === 0) console.log('[bridge] failed: ' + short(e) + ' (retrying)');
      setTimeout(start, 10000);
    });
}

// --- diagnostics: count every event TikTok sends us ---
const counts = {};
const origEmit = tiktok.emit.bind(tiktok);
tiktok.emit = function (name, ...args) {
  const k = String(name);
  counts[k] = (counts[k] || 0) + 1;
  return origEmit(name, ...args);
};
setInterval(() => console.log('[bridge] info: events seen ' + JSON.stringify(counts)), 15000);

// --- chat (listen on the library's constant AND the plain name, in case they differ) ---
const onChat = d => {
  const u = d.user || d;
  const text = d.comment || d.content || '';
  // collect anything that looks like a badge so the mod can spot fan club / subscribers
  const bl = [];
  const addB = b => {
    if (b === undefined || b === null) return;
    try { bl.push((typeof b === 'string' ? b : JSON.stringify(b)).slice(0, 200)); } catch (_) {}
  };
  [].concat(d.userBadges || [], u.userBadges || [], u.badges || [], d.badges || []).forEach(addB);
  ['teamMemberLevel', 'fansLevel', 'fanClubLevel', 'fansClubLevel'].forEach(k => {
    const val = u[k] !== undefined ? u[k] : d[k];
    if (val) bl.push(k + '=' + val);
  });
  const sub = !!(d.isSubscriber || u.isSubscriber);
  console.log('[bridge] chat from ' + (u.uniqueId || '?') + ': ' + text);
  send({ type: 'chat', id: u.uniqueId, user: u.nickname || u.uniqueId, text, sub, badges: bl.join(' | ') });
};
const chatNames = [lib.WebcastEvent && lib.WebcastEvent.CHAT, 'chat'].filter((v, i, a) => v && a.indexOf(v) === i);
chatNames.forEach(n => tiktok.on(n, onChat));
console.log('[bridge] info: listening for chat events named ' + JSON.stringify(chatNames));
tiktok.on('error', e => console.log('[bridge] failed: ' + short(e)));
tiktok.on('disconnected', () => setTimeout(start, 5000));
start();
