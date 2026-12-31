package com.ios27phone.fabric;

import net.minecraft.client.Minecraft;

public final class KeybindController {
    private static String lastIncoming="";
    public static void poll(Minecraft client) {
        var island=Ios27PhoneMod.ISLAND;
        if (island.mode==com.ios27phone.core.DynamicIslandState.Mode.INCOMING_CALL
                && !island.activeCallId.equals(lastIncoming)) {
            lastIncoming=island.activeCallId;
            if (client.gui.screen() instanceof DeviceScreen && !(client.gui.screen() instanceof PhoneScreen))
                PhoneScreen.open(client);
        }
        if (island.activeCallId.isEmpty()) lastIncoming="";
        boolean open = false, call = false;
        while (PhoneKeys.OPEN.consumeClick()) open = true;
        while (PhoneKeys.CALL.consumeClick()) call = true;
        if (open && client.gui.screen() == null) {
            if (Ios27PhoneMod.IDENTITY == null || !Ios27PhoneMod.IDENTITY.setupComplete) SetupScreen.open(client);
            else PhoneScreen.open(client);
        }
        if (call && !(client.gui.screen() instanceof SetupScreen) && Ios27PhoneMod.IDENTITY != null
                && Ios27PhoneMod.IDENTITY.setupComplete) PhoneScreen.open(client);
        Ios27PhoneMod.tick();
    }
}
