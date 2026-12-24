const http = require("http");
const WebSocket = require("ws");

const PORT = process.env.PORT || 10000;

const server = http.createServer((req, res) => {
  if (req.url === "/health" || req.url === "/") {
    res.writeHead(200, { "Content-Type": "application/json" });
    res.end(JSON.stringify({ ok: true, service: "fabric-phone-relay" }));
    return;
  }
  res.writeHead(404);
  res.end("Not found");
});

const wss = new WebSocket.Server({ server });

// phone -> Set<WebSocket>
const socketsByPhone = new Map();
// phone -> { phone, name, mcName }
const directoryByPhone = new Map();
// ws -> normalized phone
const phoneBySocket = new Map();

function normalizePhone(raw) {
  if (!raw) return "";
  const digits = String(raw).replace(/[^0-9]/g, "");
  if (!digits) return "";
  if (digits.length === 10) return `+1${digits}`;
  return `+${digits}`;
}

function sendJson(ws, payload) {
  if (ws && ws.readyState === WebSocket.OPEN) {
    ws.send(JSON.stringify(payload));
  }
}

function sendToPhone(targetPhone, payload) {
  const norm = normalizePhone(targetPhone);
  const set = socketsByPhone.get(norm);
  if (!set || set.size === 0) return false;
  for (const ws of set) {
    sendJson(ws, payload);
  }
  return true;
}

function broadcastDirectory() {
  const entries = Array.from(directoryByPhone.values());
  for (const entry of entries) {
    sendToPhone(entry.phone, {
      type: "DIRECTORY_SNAPSHOT",
      users: entries,
    });
    // Also emit individual DIRECTORY events for compatibility with RelayClient
    for (const u of entries) {
      sendToPhone(entry.phone, {
        type: "DIRECTORY",
        phone: u.phone,
        mcName: u.mcName || u.name || "",
      });
    }
  }
}

function cleanupSocket(ws) {
  const phone = phoneBySocket.get(ws);
  phoneBySocket.delete(ws);
  if (!phone) return;

  const set = socketsByPhone.get(phone);
  if (set) {
    set.delete(ws);
    if (set.size === 0) {
      socketsByPhone.delete(phone);
      directoryByPhone.delete(phone);
      broadcastDirectory();
    }
  }
}

wss.on("connection", (ws) => {
  ws.on("message", (raw) => {
    let msg;
    try {
      msg = JSON.parse(raw.toString("utf8"));
    } catch {
      return;
    }
    if (!msg || typeof msg.type !== "string") return;

    const type = msg.type.toUpperCase();

    if (type === "REGISTER") {
      const phone = normalizePhone(msg.phone);
      if (!phone) return;

      const prev = phoneBySocket.get(ws);
      if (prev && prev !== phone) {
        cleanupSocket(ws);
      }

      phoneBySocket.set(ws, phone);
      if (!socketsByPhone.has(phone)) {
        socketsByPhone.set(phone, new Set());
      }
      socketsByPhone.get(phone).add(ws);

      directoryByPhone.set(phone, {
        phone,
        name: String(msg.name || msg.mcName || ""),
        mcName: String(msg.mcName || msg.name || ""),
      });

      sendJson(ws, { type: "REGISTERED", phone });
      broadcastDirectory();
      return;
    }

    const from = normalizePhone(msg.from || phoneBySocket.get(ws));
    const to = normalizePhone(msg.to);

    if (type === "MSG") {
      if (!to || typeof msg.text !== "string") return;
      const delivered = sendToPhone(to, {
        type: "MSG",
        from,
        to,
        text: msg.text,
        timestamp: Date.now(),
      });
      if (delivered && from) {
        sendToPhone(from, {
          type: "DELIVERED",
          from: to,
          to: from,
        });
      }
      return;
    }

    if (type === "TYPING" || type === "DELIVERED") {
      if (!to) return;
      sendToPhone(to, {
        type,
        from,
        to,
      });
      return;
    }

    if (
      type === "CALL_INVITE" ||
      type === "CALL_ACCEPT" ||
      type === "CALL_DECLINE" ||
      type === "CALL_END"
    ) {
      if (!to) return;
      const ok = sendToPhone(to, {
        type,
        from,
        to,
        mode: msg.mode || "AUDIO",
      });
      if (!ok && type === "CALL_INVITE" && from) {
        sendToPhone(from, {
          type: "CALL_DECLINE",
          from: to,
          to: from,
          reason: "OFFLINE",
        });
      }
    }
  });

  ws.on("close", () => cleanupSocket(ws));
  ws.on("error", () => cleanupSocket(ws));
});

server.listen(PORT, () => {
  console.log(`fabric-phone-relay listening on port ${PORT}`);
});
