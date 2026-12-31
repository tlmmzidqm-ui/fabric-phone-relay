package com.ios27phone.fabric;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class PhoneStyle {
    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        rounded(g,x,y,w,h,16,0xff444852);
        rounded(g,x+1,y+1,w-2,h-2,15,0xff14151a);
        g.fill(x + w/2 - 22, y + 6, x + w/2 + 22, y + 10, 0xff050506);
        g.fill(x + w/2 - 30, y + h - 6, x + w/2 + 30, y + h - 4, 0xff777982);
    }
    static void rounded(GuiGraphicsExtractor g,int x,int y,int w,int h,int radius,int color) {
        if (w<=0 || h<=0) return;
        radius=Math.max(0,Math.min(radius,Math.min(w,h)/2));
        if (radius==0) { g.fill(x,y,x+w,y+h,color); return; }
        g.fill(x,y+radius,x+w,y+h-radius,color);
        for (int d=0;d<radius;d++) {
            int inset=(int)Math.ceil(radius-Math.sqrt(radius*radius-(radius-d-.5)*(radius-d-.5)));
            g.fill(x+inset,y+d,x+w-inset,y+d+1,color);
            g.fill(x+inset,y+h-1-d,x+w-inset,y+h-d,color);
        }
    }
    static void label(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
        g.text(font, text, x, y, color, false);
    }
    static String fit(Font font, String text, int width) {
        if (text == null) return "";
        if (font.width(text) <= width) return text;
        while (!text.isEmpty() && font.width(text + "…") > width) text = text.substring(0, text.length()-1);
        return text + "…";
    }
}
