package com.ios27phone.fabric;

import com.ios27phone.core.ContactProfile;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.Date;
import java.text.DateFormat;

final class MessageDetailScreen extends Screen {
    private final Screen previous;
    private final ContactProfile.ChatMessage message;
    private int page, x, y, w, h;
    MessageDetailScreen(Screen previous, ContactProfile.ChatMessage message) {
        super(Component.literal("Message")); this.previous = previous; this.message = message;
    }
    @Override protected void init() {
        clearWidgets();
        w = Math.min(280,width-12); h = Math.min(314,height-8); x = (width-w)/2; y = (height-h)/2;
        int lines = Math.max(1,(h-120)/12);
        int pages = Math.max(1,(font.split(Component.literal(message.text),w-32).size()+lines-1)/lines);
        page = Math.min(page,pages-1);
        if (pages > 1) {
            addRenderableWidget(new PhoneButton("Previous",x+14,y+h-53,(w-32)/2,18, () -> { page=Math.max(0,page-1); init(); }));
            addRenderableWidget(new PhoneButton("Next",x+w/2+2,y+h-53,(w-32)/2,18, () -> { page=Math.min(pages-1,page+1); init(); }));
        }
        addRenderableWidget(new PhoneButton("Back",x+14,y+h-29,w-28,20,this::onClose));
    }
    @Override public void onClose() { minecraft.gui.setScreen(previous); }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float dt) { g.fill(0,0,width,height,0x88000000); }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        PhoneStyle.panel(g,x,y,w,h);
        PhoneStyle.label(g,font,message.outgoing ? "You · " + message.deliveryState : "Received",x+14,y+20,0xffb7bdc9);
        String time = DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(message.timestampMs));
        PhoneStyle.label(g,font,time,x+14,y+40,0xff9ca3af);
        var lines = font.split(Component.literal(message.text),w-32);
        int count = Math.max(1,(h-120)/12);
        for (int i=0;i<count && page*count+i<lines.size();i++)
            g.text(font,lines.get(page*count+i),x+16,y+60+i*12,0xffffffff,false);
        super.extractRenderState(g,mx,my,dt);
    }
    @Override public boolean isPauseScreen() { return false; }
}
