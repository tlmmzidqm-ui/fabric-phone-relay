package com.ios27phone.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

public final class PhoneKeys {
    public static final KeyMapping OPEN = new KeyMapping("key.ios27phone.open", InputConstants.KEY_F9, KeyMapping.Category.MISC);
    public static final KeyMapping CALL = new KeyMapping("key.ios27phone.call", InputConstants.KEY_F8, KeyMapping.Category.MISC);
    public static void change(KeyMapping mapping, InputConstants.Key key) {
        mapping.setKey(key);
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
    }
}
