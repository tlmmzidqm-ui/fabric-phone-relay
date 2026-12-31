import http from 'node:http';
import { WebSocketServer, WebSocket } from 'ws';
import { createHash, createPublicKey, randomBytes, verify } from 'node:crypto';
import { DatabaseSync } from 'node:sqlite';
import { mkdirSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import { createGroups } from './groups.js';
import { createReceipts } from './receipts.js';
import { createWorlds } from './worlds.js';

export function phoneForKey(der) {
  return (BigInt('0x' + createHash('sha256').update(der).digest('hex')) % 10000000000n)
    .toString().padStart(10, '0');
}
const valid = p => typeof p === 'string' && /^\d{10}$/.test(p);
const idValid = id => typeof id === 'string' && /^[a-f0-9-]{36}$/i.test(id);
const send = (ws, obj) => {
  if (ws?.readyState === WebSocket.OPEN && ws.bufferedAmount < 256000)
    ws.send(JSON.stringify(obj));
};

export function createRelay({ database = process.env.DATA_PATH || './data/relay.sqlite' } = {}) {
  if (database !== ':memory:') mkdirSync(dirname(resolve(database)), { recursive: true });
  const db = new DatabaseSync(database);
  db.exec(`CREATE TABLE IF NOT EXISTS messages (
    id TEXT PRIMARY KEY, sender TEXT NOT NULL, recipient TEXT NOT NULL,
    body TEXT NOT NULL, time INTEGER NOT NULL);
    CREATE INDEX IF NOT EXISTS recipient_idx ON messages(recipient);
    CREATE INDEX IF NOT EXISTS time_idx ON messages(time);`);
  const insert = db.prepare('INSERT OR IGNORE INTO messages VALUES (?, ?, ?, ?, ?)');
  const get = db.prepare('SELECT * FROM messages WHERE recipient = ? ORDER BY time LIMIT 500');
  const remove = db.prepare('DELETE FROM messages WHERE id = ? AND recipient = ?');
  const lookup = db.prepare('SELECT sender FROM messages WHERE id = ? AND recipient = ?');
  const expire = db.prepare('DELETE FROM messages WHERE time < ?');
  const size = db.prepare('SELECT count(*) AS count FROM messages');
  expire.run(Date.now() - 30 * 86400000);
  const online = new Map(), calls = new Map();
  const receipts=createReceipts(db,online,send);
  const worlds=createWorlds(online,send);
  const groups = createGroups(db,online,send,p => [...calls.values()].some(c => c.from===p || c.to===p),receipts);
  const server = http.createServer((req, res) => {
    res.writeHead(200, { 'content-type': 'application/json' });
    res.end(JSON.stringify({ service: 'fabric-phone-relay', online: online.size }));
  });
  const wss = new WebSocketServer({ server, maxPayload: 64000, perMessageDeflate: false });
  const notifyPresence = phone => {
    for (const ws of online.values()) if (ws.subscriptions?.has(phone))
      send(ws, { type: 'presence_update', phone, online: online.has(phone) });
  };
  const deliver = row => ({ type: 'chat_message', messageId: row.id, from: row.sender,
    to: row.recipient, text: row.body, timestampMs: row.time });
  const finish = (id, reason) => {
    const c = calls.get(id);
    if (!c) return;
    calls.delete(id);
    if (!c.active && reason!=='Declined')
      receipts.event('missed:'+id,c.to,{type:'missed_call',callId:id,from:c.from,timestampMs:c.time});
    for (const [a,b] of [[c.from,c.to],[c.to,c.from]])
      send(online.get(a), { type: 'call_hangup', callId: id, from: b, reason });
  };
  wss.on('connection', (ws,req) => {
    if (worlds.attach(ws,req)) return;
    const nonce = randomBytes(32).toString('base64url');
    let phone = null, windowStart = Date.now(), count = 0, chatStart = Date.now(), chatCount = 0;
    ws.subscriptions = new Set();
    const authTimer = setTimeout(() => { if (!phone) ws.close(1008, 'Authentication required'); }, 10000);
    send(ws, { type: 'auth_challenge', nonce });
    ws.on('error', () => {});
    ws.on('message', (raw, binary) => {
      if (binary) return ws.close(1003, 'Text only');
      if (Date.now() - windowStart > 1000) { windowStart = Date.now(); count = 0; }
      if (++count > 260) return ws.close(1008, 'Rate limit');
      let m;
      try { m = JSON.parse(raw.toString()); } catch { return; }
      if (!m || typeof m !== 'object') return;
      if (!phone) {
        try {
          if (m.type !== 'register' || !valid(m.phone) || typeof m.publicKey !== 'string' ||
              typeof m.signature !== 'string') throw Error();
          const der = Buffer.from(m.publicKey, 'base64');
          const key = createPublicKey({ key: der, format: 'der', type: 'spki' });
          if (key.asymmetricKeyType !== 'ed25519' || phoneForKey(der) !== m.phone ||
              !verify(null, Buffer.from(nonce), key, Buffer.from(m.signature, 'base64'))) throw Error();
          if (online.has(m.phone)) { send(ws, { type: 'error', message: 'Phone already connected' }); return ws.close(1008); }
          phone = m.phone; clearTimeout(authTimer);
          online.set(phone, ws);
          send(ws, { type: 'registered' }); notifyPresence(phone);
          groups.sync(ws,phone);
          receipts.sync(ws,phone);
          for (const row of get.all(phone)) send(ws, deliver(row));
        } catch { ws.close(1008, 'Invalid identity'); }
        return;
      }
      if (m.type === 'presence_subscribe') {
        ws.subscriptions = new Set(Array.isArray(m.phones) ? m.phones.filter(valid).slice(0, 500) : []);
        send(ws, { type: 'presence_snapshot', statuses: Object.fromEntries([...ws.subscriptions].map(p => [p, online.has(p)])) });
        return;
      }
      if (m.type === 'message_ack' && idValid(m.messageId)) {
        const row = lookup.get(m.messageId, phone);
        if (row) {
          remove.run(m.messageId, phone);
          send(online.get(row.sender), { type: 'message_delivered', messageId: m.messageId, from: phone });
        }
        return;
      }
      if (groups.handle(ws,phone,m)) return;
      if (worlds.handle(ws,phone,m)) return;
      if (receipts.handle(ws,phone,m)) return;
      if (!valid(m.to) || m.to === phone) return;
      const target = online.get(m.to);
      if (groups.blockedBy(m.to,phone)) {
        if (m.type==='call_invite') send(ws,{type:'call_unavailable',callId:m.callId,reason:'Unavailable'});
        else if (m.type==='chat_message') send(ws,{type:'error',message:'Recipient unavailable'});
        return;
      }
      if (m.type === 'chat_message' && idValid(m.messageId) && typeof m.text === 'string' &&
          m.text.trim() && m.text.length <= 1000) {
        if (Date.now() - chatStart > 60000) { chatStart = Date.now(); chatCount = 0; }
        if (++chatCount > 60 || size.get().count >= 100000) {
          send(ws, { type: 'error', message: 'Message limit reached' }); return;
        }
        // Bound offline storage per recipient.
        if (get.all(m.to).length >= 500) { send(ws, { type: 'error', message: 'Recipient inbox is full' }); return; }
        const time = Date.now();
        const result = insert.run(m.messageId, phone, m.to, m.text, time);
        if (result.changes) receipts.record(m.messageId,m.to,phone);
        send(ws, { type: 'message_accepted', messageId: m.messageId, to: m.to });
        if (result.changes && target) send(target, deliver({ id: m.messageId, sender: phone, recipient: m.to, body: m.text, time }));
        return;
      }
      if (!idValid(m.callId)) return;
      if (m.type === 'call_invite') {
        if (!target) {
          receipts.event('missed:'+m.callId,m.to,{type:'missed_call',callId:m.callId,from:phone,timestampMs:Date.now()});
          send(ws, { type: 'call_unavailable', callId: m.callId, from: m.to }); return;
        }
        if (groups.busy(phone) || groups.busy(m.to) || calls.has(m.callId)) {
          send(ws, { type: 'call_unavailable', callId: m.callId, from: m.to, reason: 'Busy' }); return;
        }
        calls.set(m.callId, { from: phone, to: m.to, active: false, time: Date.now() });
        send(target, { type: 'call_invite', callId: m.callId, from: phone }); return;
      }
      const c = calls.get(m.callId);
      if (!c || !((c.from === phone && c.to === m.to) || (c.to === phone && c.from === m.to))) return;
      if (m.type === 'call_accept' && phone === c.to && !c.active) {
        c.active = true;
        send(target, { type: 'call_accept', callId: m.callId, from: phone });
      } else if (m.type === 'call_hangup') finish(m.callId, c.active ? 'Call ended' : phone===c.to ? 'Declined' : 'Cancelled');
      else if (m.type === 'video_off' && c.active)
        send(target,{type:'video_off',callId:m.callId,from:phone});
      else if (m.type === 'video' && c.active && ['front','back','face','spectate'].includes(m.mode) &&
        typeof m.data === 'string' && m.data.length >= 100 && m.data.length <= 48000 &&
        /^[A-Za-z0-9+/]+={0,2}$/.test(m.data)) {
        const key=phone===c.from?'fromVideoAt':'toVideoAt', now=Date.now();
        if (now-(c[key]||0) >= 16 && target?.bufferedAmount < 512000) {
          c[key]=now;
          send(target,{type:'video',callId:m.callId,from:phone,mode:m.mode,data:m.data});
        }
      }
      else if (m.type === 'audio' && c.active && typeof m.data === 'string' &&
        (m.data.length === 856 || m.data.length === 2560) && /^[A-Za-z0-9+/]+={0,2}$/.test(m.data))
        send(target, { type: 'audio', callId: m.callId, from: phone, data: m.data });
    });
    ws.on('close', () => {
      clearTimeout(authTimer);
      if (phone && online.get(phone) === ws) {
        online.delete(phone); notifyPresence(phone);
        worlds.disconnect(phone);
        groups.disconnect(phone);
        for (const [id,c] of calls) if (c.from === phone || c.to === phone) finish(id, 'Disconnected');
      }
    });
  });
  const sweep = setInterval(() => {
    expire.run(Date.now() - 30 * 86400000);
    groups.sweep();
    worlds.sweep();
    receipts.sweep();
    for (const [id,c] of calls) if (!c.active && Date.now() - c.time > 45000) finish(id, 'Timed out');
  }, 5000);
  sweep.unref();
  return { server, wss, close: () => { clearInterval(sweep); worlds.close(); for (const ws of wss.clients) ws.terminate();
    wss.close(); server.close(); db.close(); } };
}
if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  const relay = createRelay();
  relay.server.listen(Number(process.env.PORT || 3000), '0.0.0.0', () => console.log('Phone relay listening'));
}
