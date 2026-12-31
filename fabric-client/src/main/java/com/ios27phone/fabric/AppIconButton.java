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
        int size=Math.min(36,Math.max(14,getHeight()-13));
        int x=getX()+(getWidth()-size)/2,y=getY()+1;
        g.fill(x+3,y,x+size-3,y+size,color);
        g.fill(x,y+3,x+size,y+size-3,color);
        int cx=x+size/2,cy=y+size/2;
        if (index==4) {
            for (int i=0;i<Math.max(3,size/4);i++)
                g.fill(cx-size/8,cy-size/5+i,cx-size/8+i+1,cy-size/5+i+1,0xffffffff);
            for (int i=0;i<Math.max(3,size/4);i++)
                g.fill(cx-size/8,cy+size/5-i,cx-size/8+i+1,cy+size/5-i+1,0xffffffff);
        } else {
            int u=Math.max(1,size/12), white=0xffffffff;
            switch(index) {
                case 0 -> {
                    g.fill(cx-4*u,cy-4*u,cx-2*u,cy-1*u,white);
                    g.fill(cx-3*u,cy-2*u,cx-1*u,cy+1*u,white);
                    g.fill(cx-1*u,cy,cx+2*u,cy+3*u,white);
                    g.fill(cx+1*u,cy+2*u,cx+4*u,cy+4*u,white);
                }
                case 1 -> {
                    g.fill(cx-4*u,cy-3*u,cx+4*u,cy+2*u,white);
                    g.fill(cx-3*u,cy+2*u,cx-1*u,cy+4*u,white);
                }
                case 2 -> {
                    g.fill(cx-2*u,cy-4*u,cx+2*u,cy,white);
                    g.fill(cx-4*u,cy+u,cx+4*u,cy+4*u,white);
                }
                case 3 -> {
                    g.fill(cx-4*u,cy-4*u,cx+4*u,cy+4*u,white);
                    g.fill(cx-3*u,cy-3*u,cx+3*u,cy+3*u,color);
                    g.fill(cx,cy-2*u,cx+u,cy+u,white);
                    g.fill(cx,cy,cx+2*u,cy+u,white);
                }
                case 6 -> {
                    g.fill(cx-4*u,cy-3*u,cx+u,cy+3*u,white);
                    for (int i=0;i<4*u;i++)
                        g.fill(cx+u,cy-2*u+i,cx+2*u+i,cy-2*u+i+1,white);
                }
                case 7 -> {
                    for (int i=-4*u;i<=4*u;i++) {
                        int half=(int)Math.sqrt(16*u*u-i*i);
                        if (half>0) {
                            g.fill(cx-half,cy+i,cx-half+u,cy+i+1,white);
                            g.fill(cx+half-u,cy+i,cx+half,cy+i+1,white);
                        }
                    }
                    g.fill(cx-3*u,cy,cx+3*u,cy+u,white);
                }
                default -> {
                    g.fill(cx-4*u,cy-4*u,cx+4*u,cy+4*u,white);
                    g.fill(cx-2*u,cy-2*u,cx+2*u,cy+2*u,color);
                    g.fill(cx-u,cy-u,cx+u,cy+u,white);
                }
            }
        }
        var font=Minecraft.getInstance().font;
        g.centeredText(font,getMessage().getString(),cx,y+size+2,0xffffffff);
        int badge=index==1?ActivityService.unread():index==3?ActivityService.missedCount():0;
        if (badge>0) {
            g.fill(x+size-6,y-1,x+size+8,y+10,0xffe63843);
            g.centeredText(font,badge>99?"99+":String.valueOf(badge),x+size+1,y,0xffffffff);
        }
    }
}
