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

/** Call-scoped live frames. Camera capture is off until explicitly enabled. */
final class FaceTimeService {
    enum Mode { OFF, FRONT, FACE, SPECTATE }
    record Remote(byte[] bytes,String mode,long time) {}
    private static final ExecutorService encoder=Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"ios27phone-video"); t.setDaemon(true); return t;
    });
    private static final AtomicBoolean pending=new AtomicBoolean();
    private static volatile Mode mode=Mode.OFF;
    private static volatile Remote remote;
    private static volatile WebcamCapture webcam;
    private static volatile int generation;
    private static CameraType oldCamera;
    private static long nextFrame;
    private FaceTimeService() {}
    static Mode mode() { return mode; }
    static Remote remote() { return remote; }
    static String status() { WebcamCapture c=webcam; return c==null?"":c.status; }
    static boolean active() {
        var s=Ios27PhoneMod.ISLAND;
        return s.mode==DynamicIslandState.Mode.ACTIVE_CALL && !s.activeCallId.isEmpty() && GroupService.activeGroup.isEmpty();
    }
    static void setMode(Mode next) {
        if (!active()) return;
        cameraOff();
        if (next==Mode.OFF) return;
        mode=next; int expected=generation;
        if (next==Mode.FRONT) webcam=new WebcamCapture(bytes->transmit(bytes,Mode.FRONT,expected));
        else if (next==Mode.FACE) {
            Minecraft mc=Minecraft.getInstance();
            if (mc.level!=null) { oldCamera=mc.options.getCameraType(); mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); }
        }
    }
    private static void cameraOff() {
        Mode previous=mode; mode=Mode.OFF; generation++;
        WebcamCapture c=webcam; webcam=null; if (c!=null) c.close();
        if (oldCamera!=null) {
            var options=Minecraft.getInstance().options;
            if (options.getCameraType()==CameraType.THIRD_PERSON_FRONT) options.setCameraType(oldCamera);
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
        if (selected!=Mode.FACE && selected!=Mode.SPECTATE) return;
        Minecraft mc=Minecraft.getInstance(); long now=System.currentTimeMillis();
        // Do not share menus, chat, or the phone screen. Return to the game to share the view.
        if (mc.level==null || mc.gui.screen()!=null || now<nextFrame || !pending.compareAndSet(false,true)) return;
        nextFrame=now+350; int expected=generation;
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
        if (generation!=expected || mode!=selected || !active() || Ios27PhoneMod.RELAY==null || !FaceTimeFrames.valid(bytes)) return;
        if (selected!=Mode.FRONT && (Minecraft.getInstance().level==null || Minecraft.getInstance().gui.screen()!=null)) return;
        JsonObject p=Ios27PhoneMod.RELAY.packet("video");
        p.addProperty("to",Ios27PhoneMod.ISLAND.peerPhone10); p.addProperty("callId",Ios27PhoneMod.ISLAND.activeCallId);
        p.addProperty("mode",selected.name().toLowerCase(java.util.Locale.ROOT));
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
            if (encoded.length()>9336) return true;
            byte[] bytes=Base64.getDecoder().decode(encoded);
            if (FaceTimeFrames.valid(bytes)) remote=new Remote(bytes,msg.get("mode").getAsString(),System.currentTimeMillis());
        } catch (RuntimeException ignored) {}
        return true;
    }
}
