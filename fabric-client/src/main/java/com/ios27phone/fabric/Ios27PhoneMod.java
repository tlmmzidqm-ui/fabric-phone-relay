package com.ios27phone.fabric;

import com.ios27phone.core.*;
import com.google.gson.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.*;

public final class Ios27PhoneMod implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("ios27phone");
    public static PhoneIdentity IDENTITY;
    public static StorageManager STORAGE;
    public static RelayClient RELAY;
    public static final PresenceAndReceipts PRESENCE = new PresenceAndReceipts();
    public static final DynamicIslandState ISLAND = new DynamicIslandState();
    public static final PhoneAudio AUDIO = new PhoneAudio();
    private static long nextRing;
    public static long REVISION;
    public static String CALL_RESULT="";
    private static final Map<String,ContactProfile> PROFILES=new LinkedHashMap<>();

    @Override public void onInitializeClient() {
        try {
            STORAGE = new StorageManager(FabricLoader.getInstance().getConfigDir());
            IDENTITY = STORAGE.loadOrCreateIdentity();
            if (IdentityKeys.initialize(IDENTITY)) STORAGE.saveIdentity(IDENTITY);
            PROFILES.putAll(STORAGE.loadAllProfiles());
            GroupService.load();
            ActivityService.load();
            PhoneUpdater.start();
            OptionalMods.start();
            if (IDENTITY.setupComplete) restartRelay();
        } catch (Exception e) { LOG.error("Phone identity initialization failed", e); }
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            FaceTimeService.end();
            if (RELAY != null) RELAY.close();
            AUDIO.stop();
        }, "ios27phone-shutdown"));
    }

    public static void restartRelay() {
        FaceTimeService.end();
        if (RELAY != null) RELAY.close();
        ActivityService.disconnected();
        AUDIO.stop(); ISLAND.endCall(); PRESENCE.onlineByPhone.clear();
        if (IDENTITY == null || !IDENTITY.setupComplete) return;
        try {
            RELAY = new RelayClient(IDENTITY, PRESENCE, Ios27PhoneMod::onPacket, LOG::info);
            subscribe(); RELAY.start();
        } catch (Exception e) { LOG.error("Cannot start relay", e); }
    }

    public static void subscribe() {
        if (RELAY != null) RELAY.subscribePresence(profiles().keySet());
    }
    public static Map<String, ContactProfile> profiles() {
        return PROFILES;
    }
    private static ContactProfile profile(String number) {
        ContactProfile p = profiles().get(number);
        if (p==null) { p=new ContactProfile(); p.savedContact=false; }
        p.phoneNumber10 = number;
        if (p.customName == null || p.customName.isBlank()) p.customName = number;
        return p;
    }
    public static String name(String number) {
        if (number!=null && GroupService.groups.containsKey(number)) return GroupService.label(number);
        if (!PhoneNumbers.valid(number)) return number;
        ContactProfile p=profile(number);
        return p.isSavedContact()?p.customName:number;
    }
    public static boolean save(ContactProfile p) {
        try { STORAGE.saveProfile(p); PROFILES.put(p.phoneNumber10,p); return true; }
        catch (Exception e) { LOG.error("Cannot save phone profile", e); return false; }
    }
    public static boolean sendMessage(String to, String text) {
        if (!PhoneNumbers.valid(to) || to.equals(IDENTITY.phoneNumber10) || text.isBlank() || text.length() > 1000 || RELAY == null) return false;
        String id = UUID.randomUUID().toString();
        ContactProfile p = profile(to);
        ContactProfile.ChatMessage m = new ContactProfile.ChatMessage();
        m.messageId = id; m.senderPhone = IDENTITY.phoneNumber10; m.recipientPhone = to;
        m.text = text; m.timestampMs = System.currentTimeMillis(); m.outgoing = true;
        m.deliveryState = "SENDING";
        if (!RELAY.message(to, text, id)) return false;
        p.messages.add(m); save(p); subscribe(); return true;
    }
    public static void call(String to) {
        if (!PhoneNumbers.valid(to) || to.equals(IDENTITY.phoneNumber10) || RELAY == null ||
                ISLAND.mode == DynamicIslandState.Mode.ACTIVE_CALL || ISLAND.mode == DynamicIslandState.Mode.INCOMING_CALL ||
                ISLAND.mode == DynamicIslandState.Mode.OUTGOING_CALL) return;
        String id = RELAY.invite(to);
        if (id != null) {
            CALL_RESULT=""; GroupService.activeGroup=""; ISLAND.showOutgoingCall(id, to);
            ActivityService.begin(id,to,false,"Outgoing");
        }
        else ISLAND.showNotification("Relay offline", "Unable to call", 5000);
    }
    public static void answer() {
        if (RELAY == null || ISLAND.mode != DynamicIslandState.Mode.INCOMING_CALL) return;
        String id = ISLAND.activeCallId, peer = ISLAND.peerPhone10;
        if (!GroupService.activeGroup.isEmpty()) {
            GroupService.callSignal("group_call_join",id); activate(id,peer);
        } else if (RELAY.signal("call_accept", peer, id)) activate(id, peer);
    }
    public static void hangup() {
        boolean declined=ISLAND.mode==DynamicIslandState.Mode.INCOMING_CALL;
        if (RELAY != null && !ISLAND.activeCallId.isEmpty()) {
            if (!GroupService.activeGroup.isEmpty()) GroupService.callSignal(
                    ISLAND.mode==DynamicIslandState.Mode.INCOMING_CALL?"group_call_decline":"group_call_leave",ISLAND.activeCallId);
            else RELAY.signal("call_hangup", ISLAND.peerPhone10, ISLAND.activeCallId);
        }
        finishCall(declined?"Declined":"Call ended");
    }
    private static void finishCall(String result) {
        FaceTimeService.end();
        ActivityService.finish(result);
        AUDIO.stop(); ISLAND.endCall(); GroupService.activeGroup=""; CALL_RESULT=result;
    }
    public static void notifyMessage(String title,String text) {
        if (ISLAND.activeCallId.isEmpty()) ISLAND.showNotification(title,text,6000);
        AUDIO.tone(IDENTITY.speakerDevice,false);
    }
    private static void activate(String id, String peer) {
        ActivityService.connected();
        ISLAND.startActiveCall(id, peer);
        AUDIO.start(IDENTITY.micDevice, IDENTITY.speakerDevice,
                pcm -> {
                    if (!ISLAND.muted && RELAY != null && id.equals(ISLAND.activeCallId)) {
                        if (!GroupService.activeGroup.isEmpty()) RELAY.groupAudio(id,pcm);
                        else RELAY.audio(peer,id,pcm);
                    }
                },
                error -> Minecraft.getInstance().execute(() -> {
                    if (id.equals(ISLAND.activeCallId)) { hangup(); ISLAND.showNotification("Audio error", error, 6000); }
                }));
    }
    public static void tick() {
        ISLAND.tick();
        ActivityService.tick();
        FaceTimeService.tick();
        WorldService.tick();
        long now = System.currentTimeMillis();
        if (ISLAND.mode == DynamicIslandState.Mode.INCOMING_CALL && now >= nextRing) {
            AUDIO.tone(IDENTITY == null ? null : IDENTITY.speakerDevice, true); nextRing = now + 3000;
        }
    }
    private static void onPacket(JsonObject msg) {
        if (FaceTimeService.receive(msg)) return;
        if (WorldService.handle(msg)) return;
        String type = msg.get("type").getAsString();
        if (type.equals("group_audio")) {
            if (!GroupService.activeGroup.isEmpty() && ISLAND.mode==DynamicIslandState.Mode.ACTIVE_CALL
                    && ISLAND.activeCallId.equals(str(msg,"callId"))) {
                try { AUDIO.receive(str(msg,"from"),Base64.getDecoder().decode(str(msg,"data"))); } catch (IllegalArgumentException ignored) {}
            }
            return;
        }
        if (type.equals("audio")) {
            if (ISLAND.mode == DynamicIslandState.Mode.ACTIVE_CALL && ISLAND.activeCallId.equals(str(msg, "callId"))
                    && ISLAND.peerPhone10.equals(str(msg, "from"))) {
                try { AUDIO.receive(str(msg,"from"),Base64.getDecoder().decode(str(msg, "data"))); } catch (IllegalArgumentException ignored) {}
            }
            return;
        }
        Minecraft.getInstance().execute(() -> handle(msg, type));
    }
    private static String str(JsonObject o, String k) { return o.has(k) ? o.get(k).getAsString() : ""; }
    private static void handle(JsonObject msg, String type) {
        String from = str(msg, "from"), id = str(msg, "callId");
        if (Set.of("group_state","group_sync_end","group_removed","block_list","group_message").contains(type)) {
            GroupService.handle(msg,type); return;
        }
        switch (type) {
            case "registered" -> ActivityService.flushReads();
            case "read_confirmed" -> ActivityService.confirmed(str(msg,"messageId"));
            case "message_read" -> {
                String gid=str(msg,"groupId"), mid=str(msg,"messageId");
                if (!gid.isEmpty()) {
                    GroupProfile g=GroupService.groups.get(gid);
                    if (g!=null) {
                        for (var m:g.messages) if (mid.equals(m.messageId) && m.outgoing) m.deliveryState="READ";
                        try { STORAGE.saveGroup(g); } catch (Exception e) { return; }
                    }
                } else if (PhoneNumbers.valid(from)) {
                    ContactProfile p=profile(from);
                    for (var m:p.messages) if (mid.equals(m.messageId) && m.outgoing) m.deliveryState="READ";
                    if (!save(p)) return;
                }
                REVISION++; ActivityService.ack(msg);
            }
            case "missed_call" -> {
                if (PhoneNumbers.valid(from) && !GroupService.blocked.contains(from))
                    ActivityService.missed(str(msg,"callId"),from,msg.get("timestampMs").getAsLong());
                ActivityService.ack(msg);
            }
            case "chat_message" -> {
                if (!PhoneNumbers.valid(from)) return;
                if (GameDuelService.receiveChat(from, str(msg, "text"))) {
                    JsonObject ack=RelayClient.packet("message_ack"); ack.addProperty("messageId",str(msg,"messageId"));
                    if (RELAY!=null) RELAY.send(ack);
                    return;
                }
                if (GroupService.blocked.contains(from)) {
                    JsonObject ack=RelayClient.packet("message_ack"); ack.addProperty("messageId",str(msg,"messageId"));
                    if (RELAY!=null) RELAY.send(ack);
                    return;
                }
                ContactProfile p = profile(from);
                String mid = str(msg, "messageId");
                if (p.messages.stream().noneMatch(m -> mid.equals(m.messageId))) {
                    ContactProfile.ChatMessage m = new ContactProfile.ChatMessage();
                    m.messageId = mid; m.senderPhone = from; m.recipientPhone = IDENTITY.phoneNumber10;
                    m.text = str(msg, "text"); m.timestampMs = msg.get("timestampMs").getAsLong();
                    m.outgoing = false; m.deliveryState = "DELIVERED"; m.read=false; p.messages.add(m);
                    if (!save(p)) { p.messages.remove(m); return; }
                    REVISION++;
                    notifyMessage(p.customName,m.text);
                    subscribe();
                }
                if (RELAY != null) {
                    JsonObject ack = RelayClient.packet("message_ack"); ack.addProperty("messageId", mid); RELAY.send(ack);
                }
            }
            case "message_accepted", "message_delivered" -> {
                String number = type.equals("message_accepted") ? str(msg, "to") : from;
                if (!PhoneNumbers.valid(number)) return;
                ContactProfile p = profile(number);
                for (var m : p.messages) if (str(msg, "messageId").equals(m.messageId))
                    if (!"READ".equals(m.deliveryState)) m.deliveryState = type.equals("message_accepted") ? "SENT" : "DELIVERED";
                save(p);
                REVISION++;
            }
            case "call_invite" -> {
                if (!PhoneNumbers.valid(from)) return;
                if (!ISLAND.activeCallId.isEmpty() || GroupService.blocked.contains(from)) { if (RELAY != null) RELAY.signal("call_hangup", from, id); return; }
                CALL_RESULT=""; GroupService.activeGroup="";
                ISLAND.showIncomingCall(id, from); ActivityService.begin(id,from,false,"Incoming"); nextRing = 0;
            }
            case "group_call_invite" -> {
                String gid=str(msg,"groupId");
                if (!ISLAND.activeCallId.isEmpty() || GroupService.blocked.contains(from) || !GroupService.groups.containsKey(gid)) {
                    GroupService.callSignal("group_call_decline",id); return;
                }
                CALL_RESULT=""; GroupService.activeGroup=gid; ISLAND.showIncomingCall(id,gid);
                ActivityService.begin(id,gid,true,"Incoming"); nextRing=0;
            }
            case "group_call_started" -> {
                if (id.equals(ISLAND.activeCallId) && str(msg,"groupId").equals(GroupService.activeGroup))
                    activate(id,GroupService.activeGroup);
            }
            case "call_accept" -> {
                if (id.equals(ISLAND.activeCallId) && from.equals(ISLAND.peerPhone10)
                        && ISLAND.mode == DynamicIslandState.Mode.OUTGOING_CALL) activate(id, from);
            }
            case "call_hangup", "call_unavailable", "group_call_end" -> {
                if (id.equals(ISLAND.activeCallId)) {
                    String reason=str(msg,"reason");
                    finishCall(reason.isBlank() ? (type.equals("call_unavailable")?"Unavailable":"Call ended") : reason);
                    ISLAND.showNotification(CALL_RESULT,"",4000);
                }
            }
            case "disconnected" -> { ActivityService.disconnected(); if (!ISLAND.activeCallId.isEmpty()) finishCall("Disconnected"); }
            case "error" -> {
                if (!GroupService.activeGroup.isEmpty() && ISLAND.mode==DynamicIslandState.Mode.OUTGOING_CALL)
                    finishCall(str(msg,"message"));
                if (ISLAND.activeCallId.isEmpty()) ISLAND.showNotification("Relay", str(msg, "message"), 5000);
            }
            default -> {}
        }
    }
}
