package com.ios27phone.fabric;

import com.google.gson.*;
import com.ios27phone.core.*;
import java.util.*;
import static com.ios27phone.fabric.Ios27PhoneMod.*;

public final class GroupService {
    public static final Map<String,GroupProfile> groups=new LinkedHashMap<>();
    public static final Set<String> blocked=new HashSet<>();
    public static volatile String activeGroup="";
    private static final Gson gson=new Gson();
    public static void load() {
        try {
            groups.putAll(STORAGE.loadGroups());
            for (var g:new ArrayList<>(groups.values())) if (g.archived) remove(g.id);
        } catch (Exception ignored) {}
    }
    private static boolean save(GroupProfile g) {
        try { STORAGE.saveGroup(g); return true; } catch (Exception e) { return false; }
    }
    public static boolean send(JsonObject o) { return RELAY!=null && RELAY.send(o); }
    public static JsonObject packet(String type,String id) {
        JsonObject o=RelayClient.packet(type); if (id!=null) o.addProperty("id",id); return o;
    }
    public static boolean update(String id,String name,Collection<String> members,Collection<String> admins,boolean create) {
        JsonObject o=packet(create?"group_create":"group_edit",id);
        o.addProperty("name",name); o.add("members",gson.toJsonTree(members)); o.add("admins",gson.toJsonTree(admins));
        return send(o);
    }
    public static boolean message(String id,String text) {
        if (text.isBlank() || text.length()>1000) return false;
        JsonObject o=packet("group_send",id);
        o.addProperty("messageId",UUID.randomUUID().toString()); o.addProperty("text",text); return send(o);
    }
    public static boolean block(String phone,boolean value) {
        return ActivityService.block(phone,value);
    }
    public static void action(String type,String id) { send(packet(type,id)); }
    public static void callSignal(String type,String callId) {
        JsonObject o=packet(type,null); o.addProperty("callId",callId); send(o);
    }
    public static void call(String id) {
        JsonObject o=packet("group_call_start",id);
        String call=UUID.randomUUID().toString(); o.addProperty("callId",call);
        if (send(o)) {
            activeGroup=id; CALL_RESULT=""; ISLAND.showOutgoingCall(call,id);
            ActivityService.begin(call,id,true,"Outgoing");
        }
    }
    public static String label(String id) {
        GroupProfile g=groups.get(id); return g==null ? id : g.name;
    }
    private static List<String> strings(JsonObject o,String key) {
        List<String> list=new ArrayList<>();
        if (o.has(key) && o.get(key).isJsonArray()) for (JsonElement e:o.getAsJsonArray(key)) list.add(e.getAsString());
        return list;
    }
    private static void remove(String id) {
        try { STORAGE.deleteGroup(id); groups.remove(id); }
        catch (Exception e) { org.slf4j.LoggerFactory.getLogger("ios27phone").warn("Could not remove group",e); }
    }
    public static void handle(JsonObject o,String type) {
        String id=o.has("id")?o.get("id").getAsString():"";
        switch(type) {
            case "group_state" -> {
                GroupProfile g=groups.getOrDefault(id,new GroupProfile());
                g.id=id; g.name=o.get("name").getAsString(); g.owner=o.get("owner").getAsString(); g.archived=false;
                g.members=strings(o,"members"); g.admins=strings(o,"admins"); save(g); groups.put(id,g); REVISION++;
            }
            case "group_sync_end" -> {
                Set<String> keep=new HashSet<>(strings(o,"ids"));
                for (String key:new ArrayList<>(groups.keySet())) if (!keep.contains(key)) remove(key);
                REVISION++;
            }
            case "group_removed" -> { remove(id); REVISION++; }
            case "block_list" -> { ActivityService.blockList(strings(o,"phones")); REVISION++; }
            case "group_message" -> {
                String gid=o.get("groupId").getAsString(), from=o.get("from").getAsString();
                GroupProfile g=groups.get(gid);
                if (g==null) return;
                if (!blocked.contains(from) && g.messages.stream().noneMatch(m->id.equals(m.messageId))) {
                    var m=new ContactProfile.ChatMessage();
                    m.messageId=id; m.senderPhone=from; m.recipientPhone=gid; m.text=o.get("text").getAsString();
                    m.timestampMs=o.get("timestampMs").getAsLong(); m.outgoing=from.equals(IDENTITY.phoneNumber10);
                    m.deliveryState="DELIVERED"; m.read=m.outgoing; g.messages.add(m);
                    if (!save(g)) { g.messages.remove(m); return; }
                    REVISION++;
                    if (!m.outgoing) notifyMessage(label(gid),name(from)+": "+m.text);
                }
                JsonObject ack=packet("group_ack",id); send(ack);
            }
            default -> {}
        }
    }
}
