const { WebSocketServer } = require("ws");

const PORT = process.env.PORT || 8787;
const wss = new WebSocketServer({ port: PORT });

const online = new Map();
const inbox = new Map();

wss.on("connection", (ws) => {
  let registeredId = null;

  ws.on("message", (raw) => {
    let msg;
    try {
      msg = JSON.parse(raw.toString());
    } catch {
      return;
    }

    if (msg.type === "register" && typeof msg.phoneId === "string") {
      registeredId = msg.phoneId.trim().toUpperCase();
      online.set(registeredId, ws);

      const pending = inbox.get(registeredId) || [];
      for (const item of pending) {
        ws.send(JSON.stringify(item));
      }
      inbox.delete(registeredId);
      return;
    }

    if (msg.type === "dm" && registeredId && typeof msg.to === "string" && typeof msg.text === "string") {
      const to = msg.to.trim().toUpperCase();
      const packet = {
        type: "dm",
        from: registeredId,
        text: msg.text.slice(0, 500),
        timestamp: msg.timestamp || Date.now(),
      };

      const targetWs = online.get(to);
      if (targetWs && targetWs.readyState === 1) {
        targetWs.send(JSON.stringify(packet));
      } else {
        const queue = inbox.get(to) || [];
        queue.push(packet);
        inbox.set(to, queue);
      }
    }
  });

  ws.on("close", () => {
    if (registeredId && online.get(registeredId) === ws) {
      online.delete(registeredId);
    }
  });
});

console.log(`Phone relay listening on ws://0.0.0.0:${PORT}`);
