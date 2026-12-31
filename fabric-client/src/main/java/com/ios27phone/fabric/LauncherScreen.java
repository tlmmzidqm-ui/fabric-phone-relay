package com.ios27phone.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import java.time.*;
import java.time.format.DateTimeFormatter;

final class LauncherScreen extends DeviceScreen {
    private boolean locked=true;
    private static final String[] APPS={"Phone","Messages","Contacts","History","YouTube","Settings","FaceTime","World"};
    private static final int[] COLORS={0xff35b967,0xff3cbb70,0xff7587a3,0xffe79836,0xffe63c43,0xff687889,0xff35b967,0xff4982c8};
    LauncherScreen(Screen previous) { super("Phone home",previous); }
    private void launch(int i) {
        switch(i) {
            case 0 -> PhoneScreen.app(this,"PHONE");
            case 1 -> PhoneScreen.app(this,"MESSAGES");
            case 2 -> PhoneScreen.app(this,"CONTACTS");
            case 3 -> minecraft.gui.setScreen(new HistoryScreen(this));
            case 4 -> minecraft.gui.setScreen(new YouTubeScreen(this));
            case 5 -> PhoneScreen.app(this,"SETTINGS");
            case 6 -> minecraft.gui.setScreen(new FaceTimeScreen(this));
            case 7 -> minecraft.gui.setScreen(new WorldScreen(this));
        }
    }
    @Override protected void init() {
        clearWidgets(); layout();
        button("×",x+w-30,y+12,18,16,this::onClose);
        if (locked) {
            button("Open home screen",left(),y+h-43,wide(),24,()->{locked=false;init();});
        } else {
            int step=Math.min(70,(h-67)/4), bw=(wide()-8)/2;
            for (int i=0;i<APPS.length;i++) {
                final int app=i;
                int bx=left()+(i%2)*(bw+8), by=y+44+(i/2)*step;
                addRenderableWidget(new AppIconButton(APPS[i],COLORS[i],i,bx,by,bw,step-3,()->launch(app)));
            }
            button("Lock",left(),y+h-25,wide(),17,()->{locked=true;init();});
        }
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        PhoneStyle.panel(g,x,y,w,h);
        g.fillGradient(x+3,y+19,x+w-3,y+h-17,0xff3858a3,0xff683679);
        g.fill(x+w/2-22,y+6,x+w/2+22,y+11,0xff050506);
        String time=LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm"));
        if (locked) {
            int cx=x+w/2;
            String date=LocalDate.now().format(DateTimeFormatter.ofPattern("EEE, MMM d"));
            g.centeredText(font,date,cx,y+40,0xffe0e7ff);
            g.pose().pushMatrix();
            g.pose().translate(cx,y+53);
            g.pose().scale(2.1f,2.1f);
            g.centeredText(font,time,0,0,0xffffffff);
            g.pose().popMatrix();
            int unread=ActivityService.unread(), missed=ActivityService.missedCount();
            if (unread>0 || missed>0) {
                int yy=y+Math.min(112,h-72);
                g.fill(x+12,yy,x+w-12,yy+27,0xcc202638);
                g.centeredText(font,unread+" unread · "+missed+" missed",cx,yy+9,0xffffffff);
            }
        } else {
            g.text(font,time,left(),y+27,0xffffffff,false);
        }
        super.extractRenderState(g,mx,my,dt);
    }
}
