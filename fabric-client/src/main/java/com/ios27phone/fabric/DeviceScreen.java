package com.ios27phone.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

abstract class DeviceScreen extends Screen {
    protected int x,y,w,h;
    protected final Screen previous;
    protected DeviceScreen(String title, Screen previous) { super(Component.literal(title)); this.previous=previous; }
    protected void layout() {
        w=Math.min(220,width-10); h=Math.min(380,height-8);
        x=(width-w)/2; y=(height-h)/2;
    }
    protected int left() { return x+12; }
    protected int wide() { return w-24; }
    protected void button(String text,int bx,int by,int bw,int bh,Runnable action) {
        addRenderableWidget(new PhoneButton(text,bx,by,bw,bh,action));
    }
    protected EditBox field(String hint,String value,int bx,int by,int bw,int max) {
        EditBox box=new EditBox(font,bx,by,bw,20,Component.literal(hint));
        box.setMaxLength(max); box.setHint(Component.literal(hint)); box.setValue(value);
        addRenderableWidget(box); return box;
    }
    protected void label(GuiGraphicsExtractor g,String text,int yy,int color) {
        PhoneStyle.label(g,font,PhoneStyle.fit(font,text,wide()),left(),yy,color);
    }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float dt) { g.fill(0,0,width,height,0x88000000); }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        super.extractRenderState(g,mx,my,dt);
    }
    @Override public void onClose() { minecraft.gui.setScreen(previous); }
    @Override public boolean isPauseScreen() { return false; }
}
