const net = require('net');
let sock = null;
function connectMod() {
  sock = net.connect(8765, '127.0.0.1');
  sock.on('error', () => {});
  sock.on('close', () => { sock = null; setTimeout(connectMod, 2000); });
}
connectMod();
const send = o => { if (sock && sock.writable) sock.write(JSON.stringify(o) + '\n'); };

const user = process.argv[2];
if (!user) { console.log('[bridge] failed: no username'); process.exit(1); }

const lib = require('tiktok-live-connector');
const Conn = lib.TikTokLiveConnection || lib.WebcastPushConnection;
const tiktok = new Conn(user);

let fails = 0;
const short = e => { const m = String((e && e.message) || e); return m.length > 140 ? m.slice(0, 140) + '...' : m; };

function start() {
  tiktok.connect()
    .then(() => { fails = 0; console.log('[bridge] connected to TikTok live'); })
    .catch(e => {
      fails++;
      if (fails === 1 || fails % 6 === 0) console.log('[bridge] failed: ' + short(e) + ' (retrying)');
      setTimeout(start, 10000);
    });
}

tiktok.on('chat', d => send({
  type: 'chat',
  user: (d.user && (d.user.nickname || d.user.uniqueId)) || d.nickname || d.uniqueId,
  text: d.comment
}));
tiktok.on('disconnected', () => setTimeout(start, 5000));
start();
