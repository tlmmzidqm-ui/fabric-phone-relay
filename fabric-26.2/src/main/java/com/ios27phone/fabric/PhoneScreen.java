package com.ios27phone.fabric;

import com.ios27phone.core.DynamicIslandState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Method;

public final class PhoneScreen extends Screen {
    private EditBox numberBox;
    private EditBox messageBox;
    private String statusText = "Ready (P=Phone, F6=Small, F7=Extended, F8=Cycle)";

    public PhoneScreen() {
        super(Component.literal("iOS 27 Phone"));
    }

    public static void open(Minecraft client) {
        if (client == null) return;
        PhoneScreen screen = new PhoneScreen();
        try {
            Object gui = client.getClass().getMethod("gui").invoke(client);
            for (Method m : gui.getClass().getMethods()) {
                if (m.getName().equals("setScreen") && m.getParameterCount() == 1) {
                    m.invoke(gui, screen);
                    return;
                }
            }
        } catch (ReflectiveOperationException ignored) {}
    }

    @Override
    protected void init() {
        int phoneW = 200;
        int phoneH = 310;
        int left = (this.width - phoneW) / 2;
        int top = (this.height - phoneH) / 2;

        numberBox = new EditBox(this.font, left + 16, top + 62, phoneW - 32, 20, Component.literal("Phone Number"));
        numberBox.setHint(Component.literal("10-digit number"));
        addRenderableWidget(numberBox);

        messageBox = new EditBox(this.font, left + 16, top + 88, phoneW - 32, 20, Component.literal("Message"));
        messageBox.setHint(Component.literal("Type a message..."));
        addRenderableWidget(messageBox);

        addRenderableWidget(Button.builder(Component.literal("Send SMS"), btn -> {
            String to = numberBox.getValue().trim();
            String msg = messageBox.getValue().trim();
            if (to.isEmpty() || msg.isEmpty()) {
                statusText = "Enter number & message";
                return;
            }
            if (Ios27PhoneMod.RELAY != null) {
                Ios27PhoneMod.RELAY.sendMessage(to, msg);
                Ios27PhoneMod.ISLAND.showSmallPopup("Sent to " + to, msg, 4000L);
                statusText = "Sent!";
                messageBox.setValue("");
            }
        }).bounds(left + 16, top + 114, phoneW - 32, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Small Popup"), btn -> {
            Ios27PhoneMod.ISLAND.showSmallPopup("Small Popup", "Compact Dynamic Island toast", 5000L);
            statusText = "Showing SMALL_POPUP";
        }).bounds(left + 16, top + 140, (phoneW - 38) / 2, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Extended"), btn -> {
            Ios27PhoneMod.ISLAND.showExtendedPopup("Extended Popup", "Expanded card + controls", 8000L);
            statusText = "Showing EXTENDED_POPUP";
        }).bounds(left + 22 + (phoneW - 38) / 2, top + 140, (phoneW - 38) / 2, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Notch Only"), btn -> {
            Ios27PhoneMod.ISLAND.showNotch();
            statusText = "Showing always-on NOTCH";
        }).bounds(left + 16, top + 166, phoneW - 32, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Call"), btn -> {
            String to = numberBox.getValue().trim();
            if (to.isEmpty()) {
                statusText = "Enter a number to call";
                return;
            }
            if (Ios27PhoneMod.RELAY != null) {
                Ios27PhoneMod.RELAY.sendCallInvite(to);
                statusText = "Calling " + to + "...";
            }
        }).bounds(left + 16, top + 192, (phoneW - 38) / 2, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Hang Up"), btn -> {
            if (Ios27PhoneMod.RELAY != null && !Ios27PhoneMod.ISLAND.activeCallId.isEmpty()) {
                Ios27PhoneMod.RELAY.sendCallHangup(Ios27PhoneMod.ISLAND.activeCallId, Ios27PhoneMod.ISLAND.peerPhone10);
                statusText = "Call ended";
            } else {
                Ios27PhoneMod.ISLAND.endCall();
                statusText = "Returned to NOTCH";
            }
        }).bounds(left + 22 + (phoneW - 38) / 2, top + 192, (phoneW - 38) / 2, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Answer Incoming"), btn -> {
            if (Ios27PhoneMod.ISLAND.mode == DynamicIslandState.Mode.INCOMING_CALL && Ios27PhoneMod.RELAY != null) {
                Ios27PhoneMod.RELAY.sendCallAccept(Ios27PhoneMod.ISLAND.activeCallId, Ios27PhoneMod.ISLAND.peerPhone10);
                statusText = "Call connected";
            } else {
                statusText = "No incoming call";
            }
        }).bounds(left + 16, top + 218, phoneW - 32, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Close"), btn -> onClose())
                .bounds(left + 16, top + 244, phoneW - 32, 20).build());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
