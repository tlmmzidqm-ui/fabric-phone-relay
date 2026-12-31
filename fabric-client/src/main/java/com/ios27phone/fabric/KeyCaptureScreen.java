package com.ios27phone.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

final class KeyCaptureScreen extends Screen {
    private final Screen previous;
    KeyCaptureScreen(Screen previous) { super(Component.literal("Phone key")); this.previous = previous; }
    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() != InputConstants.KEY_ESCAPE) PhoneKeys.change(PhoneKeys.OPEN, InputConstants.getKey(event));
        onClose(); return true;
    }
    @Override public void onClose() { minecraft.gui.setScreen(previous); }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        g.fill(0,0,width,height,0xdd101116);
        g.centeredText(font,"Press a key to open Phone",width/2,height/2-10,0xffffffff);
        g.centeredText(font,"Escape to cancel",width/2,height/2+8,0xffaeb5c1);
    }
}
