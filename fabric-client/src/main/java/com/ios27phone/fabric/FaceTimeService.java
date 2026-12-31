package com.ios27phone.fabric;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import com.ios27phone.core.DynamicIslandState;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.slf4j.LoggerFactory;
import java.awt.image.BufferedImage;
import java.util.Base64;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Call-scoped in-Minecraft live camera frames. Supports Front (selfie), Back (first-person), and Spectate (third-person back) with selectable FPS. */
final class FaceTimeService {
    enum Mode { OFF, FRONT, BACK, SPECTATE }
    static final int[] FPS_OPTIONS = { 5, 10, 15, 20, 30, 60 };

    record Remote(byte[] bytes,String mode,long time) {}
    private static final ExecutorService encoder=Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"ios27phone-video"); t.setDaemon(true); return t;
    });
    private static final AtomicBoolean pending=new AtomicBoolean();
    private static volatile Mode mode=Mode.OFF;
    private static volatile int fps=30;
    private static volatile Remote remote;
    private static volatile Remote local;
    private static volatile int generation;
    private static CameraType oldCamera;
    private static long nextFrame;

    private FaceTimeService() {}
    static Mode mode() { return mode; }
    static int fps() { return fps; }
    static void cycleFps() {
        for (int i=0;i<FPS_OPTIONS.length;i++) {
            if (FPS_OPTIONS[i]==fps) { fps=FPS_OPTIONS[(i+1)%FPS_OPTIONS.length]; return; }
        }
        fps=30;
    }
    static Remote remote() { return remote; }
    static Remote local() { return local; }
    static String status() {
        if (mode==Mode.OFF) return "";
        return switch(mode) {
            case FRONT -> "Front camera ("+fps+" FPS)";
            case BACK -> "Back camera ("+fps+" FPS)";
            case SPECTATE -> "Spectate view ("+fps+" FPS)";
            default -> "";
        };
    }
    static boolean active() {
        var s=Ios27PhoneMod.ISLAND;
        return s.mode==DynamicIslandState.Mode.ACTIVE_CALL && !s.activeCallId.isEmpty() && GroupService.activeGroup.isEmpty();
    }
    static void setMode(Mode next) {
        if (!active()) return;
        cameraOff();
        if (next==Mode.OFF) return;
        mode=next;
        nextFrame=0;
        Minecraft mc=Minecraft.getInstance();
        if (mc.level!=null) {
            if (oldCamera==null) oldCamera=mc.options.getCameraType();
            CameraType target=switch(next) {
                case FRONT -> CameraType.THIRD_PERSON_FRONT;
                case BACK -> CameraType.FIRST_PERSON;
                case SPECTATE -> CameraType.THIRD_PERSON_BACK;
                default -> oldCamera;
            };
            if (target!=null) mc.options.setCameraType(target);
        }
    }
    private static void cameraOff() {
        Mode previous=mode; mode=Mode.OFF; generation++; local=null;
        if (oldCamera!=null) {
            Minecraft.getInstance().options.setCameraType(oldCamera);
            oldCamera=null;
        }
        if (previous!=Mode.OFF && active() && Ios27PhoneMod.RELAY!=null) {
            JsonObject p=Ios27PhoneMod.RELAY.packet("video_off");
            p.addProperty("to",Ios27PhoneMod.ISLAND.peerPhone10); p.addProperty("callId",Ios27PhoneMod.ISLAND.activeCallId);
            Ios27PhoneMod.RELAY.send(p);
        }
    }
    static void end() { cameraOff(); remote=null; }
    static void tick() {
        if (!active()) { if (mode!=Mode.OFF || remote!=null) end(); return; }
        Mode selected=mode;
        if (selected==Mode.OFF) return;
        Minecraft mc=Minecraft.getInstance(); long now=System.currentTimeMillis();
        // Do not share menus, chat, or the phone screen. Return to the game to share the camera view.
        if (mc.level==null || mc.gui.screen()!=null || now<nextFrame || !pending.compareAndSet(false,true)) return;
        long interval=Math.max(16L,1000L/Math.max(1,fps));
        nextFrame=now+interval;
        int expected=generation;
        try {
            Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image->{
                try (NativeImage owned=image) {
                    if (generation!=expected || mode!=selected || !active() || mc.level==null || mc.gui.screen()!=null) {
                        pending.set(false); return;
                    }
                    BufferedImage small=FaceTimeFrames.thumbnail(owned);
                    encoder.execute(()->{
                        try { transmit(FaceTimeFrames.encode(small),selected,expected); }
                        catch (Exception e) { LoggerFactory.getLogger("ios27phone").debug("Video encoding failed",e); }
                        finally { pending.set(false); }
                    });
                } catch (Exception e) { pending.set(false); }
            });
        } catch (RuntimeException e) { pending.set(false); }
    }
    private static void transmit(byte[] bytes,Mode selected,int expected) {
        if (generation!=expected || mode!=selected || !active() || !FaceTimeFrames.valid(bytes)) return;
        if (Minecraft.getInstance().level==null || Minecraft.getInstance().gui.screen()!=null) return;
        String wireMode = selected == Mode.BACK ? "face" : selected.name().toLowerCase(java.util.Locale.ROOT);
        local=new Remote(bytes,wireMode,System.currentTimeMillis());
        if (Ios27PhoneMod.RELAY==null) return;
        JsonObject p=Ios27PhoneMod.RELAY.packet("video");
        p.addProperty("to",Ios27PhoneMod.ISLAND.peerPhone10); p.addProperty("callId",Ios27PhoneMod.ISLAND.activeCallId);
        p.addProperty("mode",wireMode);
        p.addProperty("data",Base64.getEncoder().encodeToString(bytes)); Ios27PhoneMod.RELAY.send(p);
    }
    static boolean receive(JsonObject msg) {
        if (!msg.has("type")) return false;
        String type=msg.get("type").getAsString();
        if (!type.equals("video") && !type.equals("video_off")) return false;
        try {
            var s=Ios27PhoneMod.ISLAND;
            if (!active() || !s.activeCallId.equals(msg.get("callId").getAsString()) || !s.peerPhone10.equals(msg.get("from").getAsString())) return true;
            if (type.equals("video_off")) { remote=null; return true; }
            String encoded=msg.get("data").getAsString();
            if (encoded.length()>48000) return true;
            byte[] bytes=Base64.getDecoder().decode(encoded);
            if (FaceTimeFrames.valid(bytes)) remote=new Remote(bytes,msg.get("mode").getAsString(),System.currentTimeMillis());
        } catch (RuntimeException ignored) {}
        return true;
    }
}
