package com.ios27phone.core;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class RelayClient {
    private static final Gson GSON = new Gson();
    private final String relayUrl;
    private final String phone10;
    private final PresenceAndReceipts presence;
    private final DynamicIslandState island;
    private final Consumer<String> onLog;
    private final KeyPair keyPair;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "ios27phone-relay");
        t.setDaemon(true);
        return t;
    });

    private volatile WebSocket socket;
    private volatile boolean closed = false;

    public RelayClient(String relayUrl, String phone10, PresenceAndReceipts presence, DynamicIslandState island, Consumer<String> onLog) {
        this.relayUrl = (relayUrl == null || relayUrl.isBlank()) ? StorageManager.DEFAULT_RELAY_URL : relayUrl;
        this.phone10 = phone10;
        this.presence = presence;
        this.island = island;
        this.onLog = onLog != null ? onLog : s -> {};
        this.keyPair = generateEd25519KeyPair();
    }

    private static KeyPair generateEd25519KeyPair() {
        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("Ed25519");
            return kpg.generateKeyPair();
        } catch (Exception e) {
            return null;
        }
    }

    public boolean isConnected() {
        return socket != null;
    }

    public void start() {
        connectNow();
        scheduler.scheduleWithFixedDelay(() -> {
            if (!closed && socket == null) {
                connectNow();
            }
        }, 10, 15, TimeUnit.SECONDS);
    }

    private void connectNow() {
        try {
            HttpClient client = HttpClient.newHttpClient();
            client.newWebSocketBuilder()
                    .buildAsync(URI.create(relayUrl), new Listener())
                    .whenComplete((ws, err) -> {
                        if (err != null) {
                            onLog.accept("[iOS27Phone] Relay connect failed: " + err.getMessage());
                            return;
                        }
                        socket = ws;
                        onLog.accept("[iOS27Phone] Connected to relay: " + relayUrl);
                    });
        } catch (Exception e) {
            onLog.accept("[iOS27Phone] Invalid relay URL: " + relayUrl);
        }
    }

    public void sendJson(JsonObject obj) {
        WebSocket ws = socket;
        if (ws != null) {
            ws.sendText(GSON.toJson(obj), true);
        }
    }

    public void subscribePresence(List<String> phones) {
        JsonObject req = new JsonObject();
        req.addProperty("type", "presence_subscribe");
        req.add("phones", GSON.toJsonTree(phones));
        sendJson(req);
    }

    public void sendMessage(String toPhone10, String text) {
        JsonObject req = new JsonObject();
        req.addProperty("type", "chat_message");
        req.addProperty("messageId", UUID.randomUUID().toString());
        req.addProperty("from", phone10);
        req.addProperty("to", toPhone10);
        req.addProperty("text", text);
        req.addProperty("timestampMs", System.currentTimeMillis());
        sendJson(req);
    }

    public String sendCallInvite(String toPhone10) {
        String callId = UUID.randomUUID().toString();
        JsonObject req = new JsonObject();
        req.addProperty("type", "call_invite");
        req.addProperty("callId", callId);
        req.addProperty("from", phone10);
        req.addProperty("to", toPhone10);
        sendJson(req);
        island.startActiveCall(callId, toPhone10);
        island.title = "Calling...";
        return callId;
    }

    public void sendCallAccept(String callId, String toPhone10) {
        JsonObject req = new JsonObject();
        req.addProperty("type", "call_accept");
        req.addProperty("callId", callId);
        req.addProperty("from", phone10);
        req.addProperty("to", toPhone10);
        sendJson(req);
        island.startActiveCall(callId, toPhone10);
    }

    public void sendCallHangup(String callId, String toPhone10) {
        JsonObject req = new JsonObject();
        req.addProperty("type", "call_hangup");
        req.addProperty("callId", callId);
        req.addProperty("from", phone10);
        req.addProperty("to", toPhone10);
        sendJson(req);
        island.endCall();
    }

    public void sendTyping(String toPhone10, String threadId, boolean isTyping) {
        JsonObject req = new JsonObject();
        req.addProperty("type", "typing");
        req.addProperty("to", toPhone10);
        req.addProperty("threadId", threadId);
        req.addProperty("isTyping", isTyping);
        sendJson(req);
    }

    public void sendReadReceipt(String toPhone10, List<String> messageIds) {
        JsonObject req = new JsonObject();
        req.addProperty("type", "read_receipt");
        req.addProperty("to", toPhone10);
        req.add("messageIds", GSON.toJsonTree(messageIds));
        sendJson(req);
    }

    public void stop() {
        closed = true;
        WebSocket ws = socket;
        socket = null;
        if (ws != null) {
            ws.sendClose(WebSocket.NORMAL_CLOSURE, "bye");
        }
        scheduler.shutdownNow();
    }

    private String publicKeyPem() {
        if (keyPair == null) return "";
        String b64 = Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(keyPair.getPublic().getEncoded());
        return "-----BEGIN PUBLIC KEY-----\n" + b64 + "\n-----END PUBLIC KEY-----";
    }

    private String signNonce(String nonce) {
        if (keyPair == null) return "";
        try {
            Signature sig = Signature.getInstance("Ed25519");
            sig.initSign(keyPair.getPrivate());
            sig.update(nonce.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(sig.sign());
        } catch (Exception e) {
            return "";
        }
    }

    private final class Listener implements WebSocket.Listener {
        private final StringBuilder buffer = new StringBuilder();

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            buffer.append(data);
            if (last) {
                handleMessage(buffer.toString());
                buffer.setLength(0);
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            socket = null;
            onLog.accept("[iOS27Phone] Relay error: " + error.getMessage());
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            socket = null;
            onLog.accept("[iOS27Phone] Relay closed (" + statusCode + ")");
            return null;
        }

        private void handleMessage(String raw) {
            try {
                JsonObject msg = GSON.fromJson(raw, JsonObject.class);
                if (msg == null || !msg.has("type")) return;
                String type = msg.get("type").getAsString();
                switch (type) {
                    case "auth_challenge" -> {
                        String nonce = msg.get("nonce").getAsString();
                        JsonObject reg = new JsonObject();
                        reg.addProperty("type", "register");
                        reg.addProperty("phone", phone10);
                        reg.addProperty("publicKeyPem", publicKeyPem());
                        reg.addProperty("signatureB64", signNonce(nonce));
                        sendJson(reg);
                    }
                    case "presence_snapshot" -> {
                        if (msg.has("statuses") && msg.get("statuses").isJsonObject()) {
                            JsonObject st = msg.getAsJsonObject("statuses");
                            for (String key : st.keySet()) {
                                presence.setOnline(key, st.get(key).getAsBoolean());
                            }
                        }
                    }
                    case "presence_update" -> {
                        if (msg.has("phone") && msg.has("online")) {
                            presence.setOnline(msg.get("phone").getAsString(), msg.get("online").getAsBoolean());
                        }
                    }
                    case "typing" -> {
                        if (msg.has("from") && msg.has("isTyping")) {
                            presence.markTyping(msg.get("from").getAsString(), msg.get("isTyping").getAsBoolean());
                        }
                    }
                    case "chat_message" -> {
                        String from = msg.has("from") ? msg.get("from").getAsString() : "Unknown";
                        String text = msg.has("text") ? msg.get("text").getAsString() : "";
                        island.showNotification("Message from " + from, text, 5000L);
                    }
                    case "call_invite" -> {
                        String callId = msg.has("callId") ? msg.get("callId").getAsString() : UUID.randomUUID().toString();
                        String from = msg.has("from") ? msg.get("from").getAsString() : "Unknown";
                        island.showIncomingCall(callId, from);
                    }
                    case "call_accept" -> {
                        String callId = msg.has("callId") ? msg.get("callId").getAsString() : island.activeCallId;
                        String from = msg.has("from") ? msg.get("from").getAsString() : island.peerPhone10;
                        island.startActiveCall(callId, from);
                    }
                    case "call_hangup" -> island.endCall();
                    default -> {}
                }
            } catch (Exception ignored) {}
        }
    }
}
