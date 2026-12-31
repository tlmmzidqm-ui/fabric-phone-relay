import { randomBytes } from 'node:crypto';
import { WebSocket } from 'ws';

// A room code is a bearer invitation. Tunnel tokens are single-use and sent only
// over the authenticated phone connection to the owner.
export function createWorlds(online, send) {
  const rooms = new Map(), tokens = new Map();
  const secret = () => randomBytes(16).toString('hex');
  const close = ws => { if (ws?.readyState === WebSocket.OPEN) ws.close(1000, 'World closed'); };
  const end = link => {
    if (link.ended) return;
    link.ended = true;
    tokens.delete(link.token);
    link.room.links.delete(link);
    close(link.guest); close(link.host);
    link.queue.length = 0;
  };
  const remove = room => {
    rooms.delete(room.code);
    for (const link of [...room.links]) end(link);
  };
  const forward = (link, target, data, binary) => {
    if (link.ended) return;
    const now = Date.now();
    // Bound bandwidth, tiny-frame floods and pre-connection buffering.
    const elapsed = Math.max(0, now - link.budgetAt);
    link.budget = Math.min(16 * 1024 * 1024, link.budget + elapsed * 8192);
    link.frames = Math.min(4096, link.frames + elapsed * 2);
    link.budgetAt = now;
    if (!binary || data.length < 1 || data.length > 8192 || data.length > link.budget || link.frames < 1) return end(link);
    link.budget -= data.length; link.frames--;
    if (!target) {
      if (link.queued + data.length > 262144 || link.queue.length >= 128) return end(link);
      link.queue.push(Buffer.from(data)); link.queued += data.length; return;
    }
    if (target.readyState !== WebSocket.OPEN || target.bufferedAmount > 1048576) return end(link);
    target.send(data, { binary: true }, err => { if (err) end(link); });
  };
  return {
    handle(ws, phone, m) {
      if (m.type === 'world_open') {
        if (typeof m.requestId !== 'string' || !/^[a-f0-9-]{36}$/.test(m.requestId)) return true;
        for (const room of rooms.values()) if (room.owner === phone) remove(room);
        if (rooms.size >= 200) { send(ws, { type: 'world_error', requestId:m.requestId, message: 'Relay is full' }); return true; }
        const code = secret();
        rooms.set(code, { code, owner: phone, links: new Set() });
        send(ws, { type: 'world_ready', code, requestId:m.requestId }); return true;
      }
      if (m.type === 'world_close') {
        const room = rooms.get(m.code);
        if (room?.owner === phone) remove(room);
        return true;
      }
      return false;
    },
    attach(ws, req) {
      let url;
      try { url = new URL(req.url, 'http://localhost'); } catch { return false; }
      if (url.pathname !== '/world-tunnel') return false;
      ws.on('error', () => {});
      const code = req.headers['x-phone-world-code'], token = req.headers['x-phone-world-token'];
      if (code && !token) {
        const room = rooms.get(code), owner = room && online.get(room.owner);
        const total = [...rooms.values()].reduce((n, r) => n + r.links.size, 0);
        if (!room || !owner || room.links.size >= 8 || total >= 128) { ws.close(1008, 'Invalid or full world'); return true; }
        const link = { room, token: secret(), guest: ws, host: null, queue: [], queued: 0, created: Date.now(), ended: false,
          budget: 16 * 1024 * 1024, frames: 4096, budgetAt: Date.now() };
        room.links.add(link); tokens.set(link.token, link);
        ws.on('message', (data, binary) => forward(link, link.host, data, binary));
        ws.on('close', () => end(link));
        send(owner, { type: 'world_connect', token: link.token });
        return true;
      }
      if (token && !code) {
        const link = tokens.get(token);
        if (!link || link.ended || link.host) { ws.close(1008, 'Invalid tunnel token'); return true; }
        tokens.delete(token); link.host = ws;
        ws.on('message', (data, binary) => forward(link, link.guest, data, binary));
        ws.on('close', () => end(link));
        for (const data of link.queue) forward(link, ws, data, true);
        link.queue.length = 0; link.queued = 0;
        return true;
      }
      ws.close(1008, 'Invalid tunnel'); return true;
    },
    disconnect(phone) { for (const room of [...rooms.values()]) if (room.owner === phone) remove(room); },
    sweep() { for (const link of [...tokens.values()]) if (Date.now() - link.created > 15000) end(link); },
    close() { for (const room of [...rooms.values()]) remove(room); }
  };
}
