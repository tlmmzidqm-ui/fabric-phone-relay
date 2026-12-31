package com.ios27phone.fabric;

import com.ios27phone.core.ContactProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

final class ChatBubbleButton extends Button {
    private final ContactProfile.ChatMessage message;
    private final String sender;
    ChatBubbleButton(ContactProfile.ChatMessage m,String sender,int x,int y,int w,Runnable action) {
        super(x,y,w,40,Component.literal(sender+": "+m.text),b->action.run(),DEFAULT_NARRATION);
        message=m; this.sender=sender;
    }
    @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float dt) {
        var font=Minecraft.getInstance().font;
        int x=getX(), y=getY(), width=getWidth(), max=width-16;
        var lines=font.split(Component.literal(message.text==null?"":message.text),max-12);
        int count=Math.max(1,Math.min(2,lines.size()));
        int bw=Math.min(max,Math.max(35,font.width(message.text==null?"":message.text)+12));
        if (lines.size()>1) bw=max;
        int bx=message.outgoing?x+width-bw:x;
        String title=sender;
        if (message.outgoing && "READ".equals(message.deliveryState)) title+=" · Read";
        int tw=font.width(title);
        g.text(font,PhoneStyle.fit(font,title,width),message.outgoing?x+width-Math.min(width,tw):x,y,0xffaeb7c5,false);
        int top=y+11, bottom=top+count*10+5;
        int color=message.outgoing?0xff1978e8:0xff353943;
        if (isHoveredOrFocused()) color=message.outgoing?0xff338af2:0xff454b58;
        g.fill(bx+3,top,bx+bw-3,bottom,color);
        g.fill(bx,top+3,bx+bw,bottom-3,color);
        for (int i=0;i<count && i<lines.size();i++) g.text(font,lines.get(i),bx+6,top+3+i*10,0xffffffff,false);
    }
}
