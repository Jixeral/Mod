// Started automatically by the mod:  node bridge.js <tiktok_username>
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

const { WebcastPushConnection } = require('tiktok-live-connector');
const tiktok = new WebcastPushConnection(user);

function start() {
  tiktok.connect()
    .then(() => console.log('[bridge] connected to TikTok live'))
    .catch(e => {
      console.log('[bridge] failed: ' + (e.message || e) + ' (is @' + user + ' LIVE? retrying in 10s)');
      setTimeout(start, 10000);
    });
}
tiktok.on('chat', d => send({ type: 'chat', user: d.nickname || d.uniqueId, text: d.comment }));
tiktok.on('disconnected', () => { console.log('[bridge] failed: disconnected, retrying'); setTimeout(start, 5000); });
start();
