package com.ios27phone.fabric;

import com.google.gson.*;
import com.ios27phone.core.*;
import java.util.*;
import static com.ios27phone.fabric.Ios27PhoneMod.*;

public final class ActivityService {
    public static PhoneActivity data=new PhoneActivity();
    private static boolean blocksSynced;
    private static PhoneActivity.Call current;
    private static long lastInput=System.currentTimeMillis(), startupAt, nextReadRetry;
    private static volatile long lastSummary;
    private static volatile boolean returned;
    private static boolean startupShown;
    private static long unreadRevision=Long.MIN_VALUE;
    private static int unreadCached;
    public static void input() {
        long now=System.currentTimeMillis();
        if (now-lastInput>60000 || now-lastSummary>60000) returned=true;
        lastInput=now;
    }
    public static void tick() {
        if (IDENTITY==null || !IDENTITY.setupComplete) return;
        long now=System.currentTimeMillis();
        if (startupAt==0) startupAt=now;
        if (!startupShown && now-startupAt>3000) { startupShown=true; summary(); }
        if (returned) { returned=false; summary(); }
        if (now>=nextReadRetry) {
            nextReadRetry=now+10000;
            if (!data.pendingReads.isEmpty()) flushReads();
        }
    }
    public static void summary() {
        lastSummary=System.currentTimeMillis();
        int unread=unread(), missed=missedCount();
        if ((unread>0 || missed>0) && ISLAND.activeCallId.isEmpty())
            ISLAND.showNotification("Phone",unread+" unread · "+missed+" missed calls",6000);
    }
    public static void load() {
        try { PhoneActivity loaded=STORAGE.loadActivity(); if (loaded!=null) data=loaded; }
        catch (Exception ignored) {}
        GroupService.blocked.clear(); GroupService.blocked.addAll(data.blocked);
    }
    public static boolean save() {
        try { STORAGE.saveActivity(data); return true; } catch (Exception e) { return false; }
    }
    public static void disconnected() { blocksSynced=false; }
    public static void blockList(Collection<String> remote) {
        if (blocksSynced) return;
        blocksSynced=true;
        if (!data.blocksInitialized) {
            data.blocked.addAll(remote); data.blocksInitialized=true;
            GroupService.blocked.clear(); GroupService.blocked.addAll(data.blocked); save();
        }
        syncBlocks();
    }
    private static void syncBlocks() {
        if (RELAY==null || !data.blocksInitialized) return;
        JsonObject o=RelayClient.packet("block_sync");
        o.add("phones",new Gson().toJsonTree(data.blocked)); RELAY.send(o);
    }
    public static boolean block(String phone,boolean value) {
        if (!PhoneNumbers.valid(phone) || phone.equals(IDENTITY.phoneNumber10)) return false;
        if (value && data.blocked.size()>=500 && !data.blocked.contains(phone)) return false;
        if (value) data.blocked.add(phone); else data.blocked.remove(phone);
        GroupService.blocked.clear(); GroupService.blocked.addAll(data.blocked);
        if (!save()) return false;
        syncBlocks(); REVISION++; return true;
    }
    public static void flushReads() {
        if (RELAY==null) return;
        for (var r:data.pendingReads) {
            JsonObject o=RelayClient.packet("message_read");
            o.addProperty("messageId",r.messageId);
            if (r.groupId!=null && !r.groupId.isEmpty()) o.addProperty("groupId",r.groupId);
            RELAY.send(o);
        }
    }
    public static void markRead(ContactProfile.ChatMessage m,String group) {
        if (m.outgoing || Boolean.TRUE.equals(m.read) || m.read==null || m.messageId==null) return;
        if (data.pendingReads.stream().noneMatch(r->m.messageId.equals(r.messageId))) {
            PhoneActivity.Read r=new PhoneActivity.Read(); r.messageId=m.messageId; r.groupId=group;
            data.pendingReads.add(r);
        }
        save();
        m.read=true;
    }
    public static void confirmed(String id) {
        if (data.pendingReads.removeIf(r->id.equals(r.messageId))) save();
    }
    public static void begin(String id,String peer,boolean group,String direction) {
        current=new PhoneActivity.Call(); current.id=id; current.peer=peer; current.group=group;
        current.direction=direction; current.time=System.currentTimeMillis(); current.outcome="Ringing";
    }
    public static void connected() { if (current!=null) current.outcome="Connected"; }
    public static void finish(String reason) {
        if (current==null) return;
        PhoneActivity.Call c=current; current=null;
        if ("Connected".equals(c.outcome)) {
            c.outcome="Completed"; c.duration=(System.currentTimeMillis()-c.time)/1000;
        } else {
            c.outcome=reason;
            if ("Incoming".equals(c.direction) && !"Declined".equals(reason)) c.direction="Missed";
        }
        add(c);
    }
    public static void missed(String id,String peer,long time) {
        if (data.calls.stream().anyMatch(c->Objects.equals(c.id,id))) return;
        PhoneActivity.Call c=new PhoneActivity.Call(); c.id=id; c.peer=peer; c.time=time;
        c.direction="Missed"; c.outcome="Missed"; add(c);
        if (ISLAND.activeCallId.isEmpty()) {
            ISLAND.showNotification("Missed call",Ios27PhoneMod.name(peer),6000);
            AUDIO.tone(IDENTITY.speakerDevice,false);
        }
    }
    private static void add(PhoneActivity.Call c) {
        if (data.calls.stream().anyMatch(x->Objects.equals(x.id,c.id))) return;
        data.calls.add(0,c);
        if (data.calls.size()>500) data.calls.remove(data.calls.size()-1);
        save(); REVISION++;
    }
    public static int missedCount() {
        return (int)data.calls.stream().filter(c->"Missed".equals(c.direction) && !c.seen).count();
    }
    public static int unread() {
        if (unreadRevision==REVISION) return unreadCached;
        int n=0;
        for (var p:profiles().values()) for (var m:p.messages) if (!m.outgoing && Boolean.FALSE.equals(m.read)) n++;
        for (var g:GroupService.groups.values()) for (var m:g.messages) if (!m.outgoing && Boolean.FALSE.equals(m.read)) n++;
        unreadRevision=REVISION; unreadCached=n; return n;
    }
    public static void seeCalls() {
        boolean changed=false;
        for (var c:data.calls) if (!c.seen) { c.seen=true; changed=true; }
        if (changed) { save(); REVISION++; }
    }
    public static void ack(JsonObject msg) {
        if (RELAY==null || !msg.has("eventId")) return;
        JsonObject ack=RelayClient.packet("event_ack"); ack.addProperty("eventId",msg.get("eventId").getAsString()); RELAY.send(ack);
    }
}
