import crypto from "crypto";
import http from "http";
import { WebSocketServer } from "ws";

const PORT = process.env.PORT || 10000;
const server = http.createServer((req, res) => {
  if (req.url === "/health") {
    res.writeHead(200, { "Content-Type": "application/json" });
    return res.end(JSON.stringify({ ok: true, online: socketsByPhone.size }));
  }
  res.writeHead(404);
  res.end();
});

const wss = new WebSocketServer({ server });
const socketsByPhone = new Map();
const watchersByPhone = new Map();
const challengesByWs = new WeakMap();
const inboxByPhone = new Map();

function send(ws, payload) {
  if (ws && ws.readyState === 1) ws.send(JSON.stringify(payload));
}

function broadcastPresence(phone10, online) {
  const watchers = watchersByPhone.get(phone10);
  if (!watchers) return;
  const packet = { type: "presence_update", phone: phone10, online, ts: Date.now() };
  for (const watcherPhone of watchers) {
    const ws = socketsByPhone.get(watcherPhone);
    if (ws) send(ws, packet);
  }
}

wss.on("connection", (ws) => {
  let myPhone = null;
  const nonce = crypto.randomBytes(16).toString("hex");
  challengesByWs.set(ws, nonce);
  send(ws, { type: "auth_challenge", nonce });

  ws.on("message", (raw) => {
    let msg;
    try { msg = JSON.parse(raw.toString()); } catch { return; }

    if (msg.type === "register" && /^\d{10}$/.test(msg.phone)) {
      if (!msg.publicKeyPem || !msg.signatureB64) {
        send(ws, { type: "auth_error", reason: "Missing identity proof" });
        return;
      }
      const expectedNonce = challengesByWs.get(ws);
      try {
        const key = crypto.createPublicKey(msg.publicKeyPem);
        const ok = crypto.verify(null, Buffer.from(expectedNonce), key, Buffer.from(msg.signatureB64, "base64"));
        if (!ok) {
          send(ws, { type: "auth_error", reason: "Invalid signature" });
          return;
        }
      } catch {
        send(ws, { type: "auth_error", reason: "Malformed public key" });
        return;
      }

      myPhone = msg.phone;
      socketsByPhone.set(myPhone, ws);
      send(ws, { type: "auth_ok", phone: myPhone });
      broadcastPresence(myPhone, true);

      const pending = inboxByPhone.get(myPhone) || [];
      for (const item of pending) send(ws, item);
      inboxByPhone.delete(myPhone);
      return;
    }

    if (!myPhone) return;

    if (msg.type === "presence_subscribe" && Array.isArray(msg.phones)) {
      const statuses = {};
      for (const targetPhone of msg.phones) {
        if (!/^\d{10}$/.test(targetPhone)) continue;
        if (!watchersByPhone.has(targetPhone)) watchersByPhone.set(targetPhone, new Set());
        watchersByPhone.get(targetPhone).add(myPhone);
        const tWs = socketsByPhone.get(targetPhone);
        statuses[targetPhone] = Boolean(tWs && tWs.readyState === 1);
      }
      send(ws, { type: "presence_snapshot", statuses });
      return;
    }

    if (msg.type === "typing") {
      const recipients = Array.isArray(msg.toList) ? msg.toList : (msg.to ? [msg.to] : []);
      const packet = {
        type: "typing",
        from: myPhone,
        isTyping: Boolean(msg.isTyping),
        threadId: msg.threadId || myPhone,
        ts: Date.now()
      };
      for (const to of recipients) {
        const target = socketsByPhone.get(to);
        if (target && target.readyState === 1) send(target, packet);
      }
      return;
    }

    if (msg.type === "sms" && /^\d{10}$/.test(msg.to) && msg.messageId) {
      const packet = {
        type: "sms",
        messageId: String(msg.messageId),
        from: myPhone,
        to: msg.to,
        threadId: msg.threadId || myPhone,
        text: String(msg.text || "").slice(0, 1000),
        ts: Date.now()
      };
      send(ws, { type: "receipt", status: "sent", messageId: packet.messageId, to: msg.to, ts: Date.now() });

      const target = socketsByPhone.get(msg.to);
      if (target && target.readyState === 1) {
        send(target, packet);
        send(ws, { type: "receipt", status: "delivered", messageId: packet.messageId, to: msg.to, ts: Date.now() });
      } else {
        const list = inboxByPhone.get(msg.to) || [];
        list.push(packet);
        inboxByPhone.set(msg.to, list);
      }
      return;
    }

    if (msg.type === "read_receipt" && /^\d{10}$/.test(msg.to) && Array.isArray(msg.messageIds)) {
      const target = socketsByPhone.get(msg.to);
      if (target && target.readyState === 1) {
        send(target, {
          type: "receipt",
          status: "read",
          from: myPhone,
          messageIds: msg.messageIds.slice(0, 100),
          ts: Date.now()
        });
      }
      return;
    }

    if (["call_invite", "call_accept", "call_reject", "call_end", "audio_frame"].includes(msg.type)) {
      const target = socketsByPhone.get(msg.to);
      if (target && target.readyState === 1) {
        send(target, { ...msg, from: myPhone });
      }
    }
  });

  ws.on("close", () => {
    if (myPhone && socketsByPhone.get(myPhone) === ws) {
      socketsByPhone.delete(myPhone);
      broadcastPresence(myPhone, false);
    }
  });
});

server.listen(PORT, () => console.log(`iOS27Phone relay v5 running on ${PORT}`));
