package com.ios27phone.fabric;

import com.ios27phone.core.PhoneActivity;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import java.text.DateFormat;
import java.util.Date;

final class HistoryScreen extends DeviceScreen {
    private int page;
    HistoryScreen(Screen previous) { super("Call history",previous); }
    static String date(long time) { return DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(time)); }
    static String peer(PhoneActivity.Call c) { return c.group?GroupService.label(c.peer):Ios27PhoneMod.name(c.peer); }
    @Override protected void init() {
        clearWidgets(); layout(); ActivityService.seeCalls();
        button("‹ Back",left(),y+14,60,18,this::onClose);
        var calls=ActivityService.data.calls;
        int count=Math.max(1,(h-105)/25);
        page=Math.min(page,Math.max(0,(calls.size()-1)/count));
        for (int i=0;i<count && page*count+i<calls.size();i++) {
            var c=calls.get(page*count+i);
            button(c.direction+" · "+peer(c),left(),y+49+i*25,wide(),22,()->minecraft.gui.setScreen(new CallDetailScreen(this,c)));
        }
        if (calls.size()>count) {
            button("‹",left(),y+h-29,wide()/2-2,20,()->{page=Math.max(0,page-1);init();});
            button("›",x+w/2+2,y+h-29,wide()/2-2,20,()->{page=Math.min((calls.size()-1)/count,page+1);init();});
        }
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        PhoneStyle.panel(g,x,y,w,h); label(g,"Call history",y+36,0xffffffff);
        if (ActivityService.data.calls.isEmpty()) label(g,"No calls yet",y+56,0xffb7bdc9);
        super.extractRenderState(g,mx,my,dt);
    }
}
