package com.ios27phone.fabric;

import com.ios27phone.core.ContactProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

final class ContactRowButton extends Button {
    private final String phone;
    ContactRowButton(ContactProfile p,int x,int y,int w,Runnable action) {
        super(x,y,w,27,Component.literal(p.customName==null?p.phoneNumber10:p.customName),b->action.run(),DEFAULT_NARRATION);
        phone=p.phoneNumber10;
    }
    @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float dt) {
        int x=getX(),y=getY(),w=getWidth();
        g.fill(x,y,x+w,y+27,isHoveredOrFocused()?0xff277de9:0xff303239);
        var font=Minecraft.getInstance().font;
        boolean online=Ios27PhoneMod.PRESENCE.isOnline(phone);
        g.text(font,PhoneStyle.fit(font,getMessage().getString(),w-12),x+6,y+3,0xffffffff,false);
        g.text(font,online?"Online":"Offline",x+6,y+15,online?0xff30d158:0xffa1a6b0,false);
    }
}
