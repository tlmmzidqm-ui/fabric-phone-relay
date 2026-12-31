package com.ios27phone.core;

import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public final class RelayClient implements AutoCloseable {
    private final PhoneIdentity identity;
    private final KeyPair keys;
    private final PresenceAndReceipts presence;
    private final Consumer<JsonObject> events;
    private final Consumer<String> log;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(15)).build();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "ios27phone-reconnect"); t.setDaemon(true); return t;
    });
    private volatile WebSocket socket;
    private volatile boolean ready, closed;
    private boolean connecting;
    private volatile List<String> subscriptions = List.of();
    private CompletableFuture<?> outgoing = CompletableFuture.completedFuture(null);
    private int pending;

    public RelayClient(PhoneIdentity identity, PresenceAndReceipts presence, Consumer<JsonObject> events, Consumer<String> log)
            throws GeneralSecurityException {
        this.identity = identity;
        this.keys = IdentityKeys.load(identity);
        this.presence = presence;
        this.events = events;
        this.log = log;
    }

    public void start() {
        timer.scheduleWithFixedDelay(this::connect, 0, 10, TimeUnit.SECONDS);
    }

    public boolean isConnected() { return ready; }

    private synchronized void connect() {
        if (closed || socket != null || connecting) return;
        try {
            String url = identity.relayUrl;
            if (url == null || url.isBlank()) url = StorageManager.DEFAULT_RELAY_URL;
            if (url.startsWith("https://")) url = "wss://" + url.substring(8);
            if (url.startsWith("http://")) url = "ws://" + url.substring(7);
            URI uri = URI.create(url);
            if (!Set.of("wss", "ws").contains(uri.getScheme())) throw new IllegalArgumentException("Use a ws or wss URL");
            connecting = true;
            http.newWebSocketBuilder().connectTimeout(java.time.Duration.ofSeconds(20)).buildAsync(uri, new Listener())
                    .whenComplete((ws, err) -> {
                        synchronized (this) { connecting = false; }
                        if (err != null) log.accept("Relay connection failed: " + err.getMessage());
                    });
        } catch (Exception e) {
            connecting = false;
            log.accept("Invalid relay URL: " + e.getMessage());
        }
    }

    public synchronized boolean send(JsonObject object) {
        if (!ready || socket == null || closed) return false;
        String type = object.has("type") ? object.get("type").getAsString() : "";
        boolean audio = Set.of("audio", "group_audio").contains(type);
        // Video frames are disposable. Keep room for audio and call control messages.
        int limit = type.equals("video") ? 3 : audio ? 8 : 128;
        if (pending >= limit) return false;
        WebSocket ws = socket;
        String payload = object.toString();
        pending++;
        outgoing = outgoing.handle((v, e) -> null).thenCompose(v -> ws.sendText(payload, true))
                .whenComplete((v, e) -> { synchronized (this) { pending--; } });
        return true;
    }

    public static JsonObject packet(String type) {
        JsonObject obj = new JsonObject(); obj.addProperty("type", type); return obj;
    }

    public boolean signal(String type, String to, String callId) {
        JsonObject obj = packet(type);
        obj.addProperty("to", to);
        obj.addProperty("callId", callId);
        return send(obj);
    }

    public String invite(String to) {
        String id = UUID.randomUUID().toString();
        return signal("call_invite", to, id) ? id : null;
    }

    public boolean message(String to, String text, String id) {
        JsonObject obj = packet("chat_message");
        obj.addProperty("to", to); obj.addProperty("text", text); obj.addProperty("messageId", id);
        return send(obj);
    }

    public void audio(String to, String callId, byte[] pcm) {
        JsonObject obj = packet("audio");
        obj.addProperty("to", to); obj.addProperty("callId", callId);
        obj.addProperty("data", Base64.getEncoder().encodeToString(pcm)); send(obj);
    }

    public void groupAudio(String callId, byte[] pcm) {
        JsonObject obj=packet("group_audio");
        obj.addProperty("callId",callId);
        obj.addProperty("data",Base64.getEncoder().encodeToString(pcm)); send(obj);
    }

    public void subscribePresence(Collection<String> phones) {
        subscriptions = phones.stream().filter(PhoneNumbers::valid).distinct().limit(500).toList();
        sendSubscriptions();
    }

    private void sendSubscriptions() {
        JsonObject obj = packet("presence_subscribe");
        obj.add("phones", new Gson().toJsonTree(subscriptions)); send(obj);
    }

    private synchronized void disconnected(WebSocket ws) {
        if (socket != ws) return;
        socket = null; ready = false; presence.onlineByPhone.clear();
        events.accept(packet("disconnected"));
    }

    @Override public synchronized void close() {
        closed = true; ready = false;
        WebSocket ws = socket; socket = null;
        if (ws != null) ws.sendClose(WebSocket.NORMAL_CLOSURE, "bye");
        timer.shutdownNow();
    }

    private final class Listener implements WebSocket.Listener {
        private final StringBuilder buffer = new StringBuilder();
        @Override public void onOpen(WebSocket ws) {
            synchronized (RelayClient.this) {
                if (closed) { ws.abort(); return; }
                socket = ws;
            }
            ws.request(1);
        }
        @Override public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            if (buffer.length() + data.length() > 100000) { ws.abort(); disconnected(ws); return null; }
            buffer.append(data);
            if (last) {
                try { handle(ws, JsonParser.parseString(buffer.toString()).getAsJsonObject()); }
                catch (Exception e) { log.accept("Invalid relay packet: " + e.getMessage()); }
                buffer.setLength(0);
            }
            ws.request(1); return null;
        }
        private void handle(WebSocket ws, JsonObject obj) throws Exception {
            String type = obj.get("type").getAsString();
            switch (type) {
                case "auth_challenge" -> {
                    Signature signature = Signature.getInstance("Ed25519");
                    signature.initSign(keys.getPrivate());
                    signature.update(obj.get("nonce").getAsString().getBytes(StandardCharsets.UTF_8));
                    JsonObject reg = packet("register");
                    reg.addProperty("phone", identity.phoneNumber10);
                    reg.addProperty("publicKey", identity.publicKey);
                    reg.addProperty("signature", Base64.getEncoder().encodeToString(signature.sign()));
                    ws.sendText(reg.toString(), true);
                }
                case "registered" -> { ready = true; sendSubscriptions(); events.accept(obj); }
                case "presence_snapshot" -> {
                    JsonObject statuses = obj.getAsJsonObject("statuses");
                    for (String phone : statuses.keySet()) presence.setOnline(phone, statuses.get(phone).getAsBoolean());
                }
                case "presence_update" -> presence.setOnline(obj.get("phone").getAsString(), obj.get("online").getAsBoolean());
                default -> events.accept(obj);
            }
        }
        @Override public void onError(WebSocket ws, Throwable error) { disconnected(ws); }
        @Override public CompletionStage<?> onClose(WebSocket ws, int code, String reason) { disconnected(ws); return null; }
    }
}
