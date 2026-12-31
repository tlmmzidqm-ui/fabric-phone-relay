package com.ios27phone.fabric;

import com.ios27phone.core.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.List;

public final class SetupScreen extends Screen {
    private int step;
    private EditBox name, relay;
    private volatile String status = "";
    private int micIndex, speakerIndex;
    private final List<String> mics = PhoneAudio.devices(true), speakers = PhoneAudio.devices(false);
    private int x, y, w, h;

    public SetupScreen() { super(Component.literal("Phone setup")); }
    public static void open(Minecraft client) { if (client != null) client.gui.setScreen(new SetupScreen()); }
    private void button(String text, int bx, int by, int bw, Runnable action) {
        addRenderableWidget(new PhoneButton(text,bx,by,bw,20,action));
    }
    private void next() { step++; status = ""; init(); }
    @Override protected void init() {
        clearWidgets();
        w = Math.min(220, width - 12); h = Math.min(380, height - 10);
        x = (width - w)/2; y = (height - h)/2;
        PhoneIdentity id = Ios27PhoneMod.IDENTITY;
        if (id == null) return;
        int bx = x + 16, bw = w - 32, bottom = y + h - 34;
        if (step == 0) button("Continue", bx, bottom, bw, this::next);
        if (step == 1) {
            name = new EditBox(font, bx, y + 79, bw, 20, Component.literal("Your name"));
            name.setMaxLength(32); name.setValue(id.displayName == null ? "" : id.displayName); addRenderableWidget(name);
            button("Next", bx, bottom, bw, () -> { id.displayName = name.getValue().isBlank() ? "iPhone User" : name.getValue().trim(); next(); });
        }
        if (step == 2) {
            boolean compact=h<220;
            micIndex = Math.max(0, mics.indexOf(id.micDevice)); speakerIndex = Math.max(0, speakers.indexOf(id.speakerDevice));
            button("Mic: " + PhoneStyle.fit(font, mics.get(micIndex), bw-45), bx, y+(compact?53:70), bw, () -> {
                micIndex = (micIndex+1)%mics.size(); id.micDevice = mics.get(micIndex); init();
            });
            button("Speaker: " + PhoneStyle.fit(font, speakers.get(speakerIndex), bw-65), bx, y+(compact?75:96), bw, () -> {
                speakerIndex = (speakerIndex+1)%speakers.size(); id.speakerDevice = speakers.get(speakerIndex); init();
            });
            button("Test mic & speaker", bx, y+(compact?97:122), bw, () -> {
                id.micDevice = mics.get(micIndex); id.speakerDevice = speakers.get(speakerIndex);
                Ios27PhoneMod.AUDIO.test(id.micDevice, id.speakerDevice, s -> status = s);
            });
            button("Next", bx, bottom, bw, () -> { id.micDevice = mics.get(micIndex); id.speakerDevice = speakers.get(speakerIndex); next(); });
        }
        if (step == 3) {
            relay = new EditBox(font, bx, y+82, bw, 20, Component.literal("Relay URL"));
            relay.setMaxLength(256); relay.setValue(id.relayUrl == null ? StorageManager.DEFAULT_RELAY_URL : id.relayUrl);
            addRenderableWidget(relay);
            button("Next", bx, bottom, bw, () -> {
                String url = relay.getValue().trim();
                if (!(url.startsWith("wss://") || url.startsWith("https://") || url.startsWith("ws://"))) {
                    status = "Enter a valid relay URL"; return;
                }
                id.relayUrl = url; next();
            });
        }
        if (step == 4) button("Get Started", bx, bottom, bw, () -> {
            id.setupComplete = true;
            try { Ios27PhoneMod.STORAGE.saveIdentity(id); } catch (Exception e) { status = "Could not save setup"; id.setupComplete = false; return; }
            Ios27PhoneMod.restartRelay(); PhoneScreen.open(minecraft);
        });
    }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float dt) { g.fill(0,0,width,height,0x88000000); }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        PhoneStyle.panel(g,x,y,w,h);
        String[] titles = {"hello", "Your name", "Audio devices", "Relay & number", "Ready to call"};
        PhoneStyle.label(g,font,"iOS 27  ·  SETUP " + (step+1) + "/5",x+16,y+19,0xff9ca3af);
        PhoneStyle.label(g,font,titles[step],x+16,y+42,0xffffffff);
        String hint = switch(step) {
            case 0 -> "Set up your phone to connect with friends.";
            case 1 -> "Your profile name stays on this device.";
            case 2 -> status.isEmpty() ? "Use headphones for the audio test." : status;
            case 3 -> "Number: " + Ios27PhoneMod.IDENTITY.phoneNumber10;
            default -> "Your permanent number is " + Ios27PhoneMod.IDENTITY.phoneNumber10;
        };
        PhoneStyle.label(g,font,PhoneStyle.fit(font,hint,w-32),x+16,y+(step == 2 ? (h<220?119:151) : 62),0xffb7bdc9);
        if (!status.isEmpty() && step != 2) PhoneStyle.label(g,font,PhoneStyle.fit(font,status,w-32),x+16,y+115,0xffffb454);
        super.extractRenderState(g,mx,my,dt);
    }
    @Override public boolean isPauseScreen() { return false; }
}
