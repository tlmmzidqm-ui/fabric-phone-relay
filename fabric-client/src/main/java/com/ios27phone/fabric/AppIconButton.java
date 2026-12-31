package com.ios27phone.fabric;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

final class AppIconButton extends Button {
    private final int color,index;
    AppIconButton(String text,int color,int index,int x,int y,int w,int h,Runnable action) {
        super(x,y,w,h,Component.literal(text),b->action.run(),DEFAULT_NARRATION);
        this.color=color; this.index=index;
    }
    @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float dt) {
        int size=Math.min(34,Math.min(getWidth()-4,Math.max(18,getHeight()-11)));
        int x=getX()+(getWidth()-size)/2,y=getY()+1;
        PhoneStyle.rounded(g,x,y,size,size,Math.max(4,size/4),color);
        if (isHoveredOrFocused()) {
            PhoneStyle.rounded(g,x,y,size,size,Math.max(4,size/4),0x28ffffff);
        }
        int cx=x+size/2,cy=y+size/2;
        AppTransition.drawIconGlyph(g,cx,cy,size,index,color);
        var font=Minecraft.getInstance().font;
        String label=getMessage().getString();
        float labelScale=font.width(label)>getWidth()+2?0.70f:0.80f;
        g.pose().pushMatrix();
        g.pose().translate(cx,y+size+2);
        g.pose().scale(labelScale,labelScale);
        g.centeredText(font,label,0,0,0xffffffff);
        g.pose().popMatrix();
        int badge=index==1?ActivityService.unread():index==3?ActivityService.missedCount():0;
        if (badge>0) {
            int bx=x+size-5, by=y-2;
            PhoneStyle.rounded(g,bx,by,12,10,5,0xffe63843);
            g.pose().pushMatrix();
            g.pose().translate(bx+6,by+1.5f);
            g.pose().scale(0.75f,0.75f);
            g.centeredText(font,badge>99?"99+":String.valueOf(badge),0,0,0xffffffff);
            g.pose().popMatrix();
        }
    }
}
