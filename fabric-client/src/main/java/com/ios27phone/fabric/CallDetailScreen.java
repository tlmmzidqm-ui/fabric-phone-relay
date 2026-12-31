package com.ios27phone.fabric;

import com.ios27phone.core.PhoneActivity;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

final class CallDetailScreen extends DeviceScreen {
    private final PhoneActivity.Call call;
    private String status="";
    CallDetailScreen(Screen previous,PhoneActivity.Call call) { super("Call details",previous); this.call=call; }
    @Override protected void init() {
        clearWidgets(); layout();
        button("‹ Back",left(),y+14,60,18,this::onClose);
        button("Call",left(),y+70,wide(),21,()->{
            if (call.group) {
                var g=GroupService.groups.get(call.peer);
        if (g==null) { status="Group unavailable"; return; }
                GroupService.call(call.peer);
            } else Ios27PhoneMod.call(call.peer);
            if (!Ios27PhoneMod.ISLAND.activeCallId.isEmpty()) PhoneScreen.open(minecraft);
            else status="Call unavailable";
        });
        if (!call.group) button(GroupService.blocked.contains(call.peer)?"Unblock number":"Block number",
                left(),y+95,wide(),21,()->{
            boolean block=!GroupService.blocked.contains(call.peer);
            status=ActivityService.block(call.peer,block)?(block?"Number blocked":"Number unblocked"):"Could not save";
            init();
        });
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        PhoneStyle.panel(g,x,y,w,h); label(g,HistoryScreen.peer(call),y+36,0xffffffff);
        label(g,call.direction+" · "+call.outcome,y+49,0xffb7bdc9);
        if (h>165) label(g,HistoryScreen.date(call.time),y+124,0xffa1a6b0);
        if (!status.isEmpty()) label(g,status,y+h-30,0xffffb454);
        super.extractRenderState(g,mx,my,dt);
    }
}
