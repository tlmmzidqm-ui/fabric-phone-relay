package com.ios27phone.fabric;

import com.ios27phone.core.ContactProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import java.util.List;

final class ConversationRowButton extends Button {
    private final String title;
    private final List<ContactProfile.ChatMessage> messages;
    private final boolean group;
    ConversationRowButton(String title,List<ContactProfile.ChatMessage> messages,boolean group,
                          int x,int y,int w,Runnable action) {
        super(x,y,w,34,Component.literal(title),b->action.run(),DEFAULT_NARRATION);
        this.title=title; this.messages=messages; this.group=group;
    }
    @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float dt) {
        var font=Minecraft.getInstance().font;
        int x=getX(),y=getY(),w=getWidth();
        g.fill(x,y,x+w,y+33,isHoveredOrFocused()?0xff324663:0xff252830);
        int color=group?0xffad65cb:0xff437fbb;
        for (int r=0;r<22;r++) {
            int inset=(int)Math.ceil(11-Math.sqrt(Math.max(0,121-(r-10.5)*(r-10.5))));
            g.fill(x+4+inset,y+6+r,x+26-inset,y+7+r,color);
        }
        String initial=title==null||title.isBlank()?"?":title.substring(0,1).toUpperCase();
        g.centeredText(font,initial,x+15,y+13,0xffffffff);
        int unread=(int)messages.stream().filter(m->!m.outgoing && Boolean.FALSE.equals(m.read)).count();
        g.text(font,PhoneStyle.fit(font,title,w-45),x+32,y+4,0xffffffff,false);
        String preview=messages.isEmpty()?"No messages yet":messages.get(messages.size()-1).text;
        g.text(font,PhoneStyle.fit(font,preview,w-46),x+32,y+18,0xffaeb7c5,false);
        if (unread>0) g.fill(x+w-8,y+12,x+w-3,y+17,0xff0a84ff);
    }
}
