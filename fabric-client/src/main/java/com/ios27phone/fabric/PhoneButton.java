package com.ios27phone.fabric;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

final class PhoneButton extends Button {
    PhoneButton(String text, int x, int y, int width, int height, Runnable action) {
        super(x, y, width, height, Component.literal(text), b -> action.run(), DEFAULT_NARRATION);
    }
    @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float dt) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        int color = isHoveredOrFocused() ? 0xff277de9 : 0xff303239;
        g.fill(x+3,y,x+w-3,y+h,color);
        g.fill(x,y+3,x+w,y+h-3,color);
        var font = Minecraft.getInstance().font;
        String label = PhoneStyle.fit(font,getMessage().getString(),w-8);
        g.centeredText(font,label,x+w/2,y+(h-8)/2,0xffffffff);
    }
}
