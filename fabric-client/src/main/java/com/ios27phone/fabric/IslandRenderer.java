package com.ios27phone.fabric;

import com.ios27phone.core.DynamicIslandState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class IslandRenderer {
    private static double width = 66, height = 16, opacity;
    private static long last;
    private static String lastPeer="", peerLabel="";
    private static long lastRevision=-1;
    public static void render(GuiGraphicsExtractor g) {
        if (Ios27PhoneMod.IDENTITY == null || !Ios27PhoneMod.IDENTITY.setupComplete) return;
        if (FaceTimeService.mode()!=FaceTimeService.Mode.OFF) {
            int x=Math.max(0,Math.min(g.guiWidth()-76,g.guiWidth()/2+115));
            g.fill(x,4,x+74,18,0xe0202925);
            g.fill(x+4,8,x+9,13,0xff30d158);
            g.text(Minecraft.getInstance().font,"Camera on",x+13,6,0xffd6ffe1,false);
        }
        var state = Ios27PhoneMod.ISLAND;
        boolean small = state.mode == DynamicIslandState.Mode.NOTCH;
        if (small && !ActivityService.data.showIdleIsland) return;
        boolean call = !state.activeCallId.isEmpty();
        long now = System.nanoTime();
        double dt = last == 0 ? .016 : Math.min(.05, (now-last)/1e9);
        last = now;
        double blend = 1-Math.exp(-15*dt);
        width += ((small ? 66 : Math.min(214,g.guiWidth()-16))-width)*blend;
        height += ((small ? 16 : 36)-height)*blend;
        opacity += ((small ? 0 : 1)-opacity)*blend;
        int w = (int)Math.round(width), h = (int)Math.round(height);
        int x = (g.guiWidth()-w)/2, y = 4;
        pill(g,x,y,w,h,0xff08090b);
        var font = Minecraft.getInstance().font;
        if (opacity > .65 && w > 150) {
            if (call && (!lastPeer.equals(state.peerPhone10) || lastRevision!=Ios27PhoneMod.REVISION)) {
                lastPeer=state.peerPhone10; peerLabel=Ios27PhoneMod.name(lastPeer); lastRevision=Ios27PhoneMod.REVISION;
            }
            String subtitle = call ? peerLabel : state.subtitle;
            g.text(font,PhoneStyle.fit(font,state.title,w-44),x+20,y+6,0xffffffff,false);
            g.text(font,PhoneStyle.fit(font,subtitle,w-44),x+20,y+20,0xffb8bbc4,false);
        }
        if (call && w > 100) {
            for (int i=0;i<3;i++) {
                int bar = 3+(int)(4*(1+Math.sin(now/180000000.0+i*1.7)));
                g.fill(x+w-20+i*4,y+h/2-bar/2,x+w-18+i*4,y+h/2+bar/2,0xff30d158);
            }
        } else {
            int dot = small ? 3 : 5;
            g.fill(x+w-12,y+h/2-dot/2,x+w-12+dot,y+h/2+dot/2+1,small ? 0xff30436a : 0xff0a84ff);
        }
    }
    private static void pill(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        int r = h/2;
        for (int row=0;row<h;row++) {
            double dy = row+.5-r;
            int inset = (int)Math.ceil(r-Math.sqrt(Math.max(0,r*r-dy*dy)));
            g.fill(x+inset,y+row,x+w-inset,y+row+1,color);
        }
    }
}
