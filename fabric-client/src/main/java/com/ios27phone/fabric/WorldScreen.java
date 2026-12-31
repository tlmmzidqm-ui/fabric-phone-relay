package com.ios27phone.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

final class WorldScreen extends DeviceScreen {
    private EditBox invite;
    private String draft="", lastCode="", lastStatus="", lastProxy="";
    private boolean lastHosting, translating, connecting;
    WorldScreen(Screen previous) { super("World",previous); }
    @Override protected void init() {
        if (invite!=null) draft=invite.getValue();
        clearWidgets(); layout();
        lastCode=WorldService.code(); lastStatus=WorldService.status(); lastHosting=WorldService.hosting(); lastProxy=WorldVersionProxy.status;
        button("‹ Back",left(),y+14,60,18,this::onClose);
        if (lastHosting) {
            button("Copy invite",left(),y+65,wide(),22,()->{
                if (!WorldService.code().isEmpty()) minecraft.keyboardHandler.setClipboard(WorldService.code());
            });
            button("Stop hosting",left(),y+92,wide(),22,()->{WorldService.stopHost();init();});
        } else {
            button("Host World",left(),y+55,wide(),22,()->{WorldService.startHost();init();});
        }
        invite=field("World invite code",draft,left(),y+86,wide(),32);
        button("Join World",left(),y+110,wide(),20,()->{
            if (minecraft.level!=null) return;
            WorldService.join(invite.getValue());
            if (WorldService.guestPort()>0) connectToPort(WorldService.guestPort());
            else init();
        });
        button("Join other version",left(),y+133,wide(),20,()->{
            if (minecraft.level!=null || translating) return;
            WorldService.join(invite.getValue());
            int port=WorldService.guestPort();
            if (port<=0) { init(); return; }
            translating=true;
            WorldVersionProxy.start(port,p->{
                translating=false;
                if (minecraft.gui.screen()==this) connectToPort(p);
                else WorldService.leaveGuest();
            });
            init();
        });
        button("ViaProxy account setup",left(),y+156,wide(),20,WorldVersionProxy::openAccounts);
    }
    void connectToPort(int port) {
        if (port<=0 || minecraft.level!=null) return;
        connecting=true;
        String address="127.0.0.1:"+port;
        ConnectScreen.startConnecting(this,minecraft,ServerAddress.parseString(address),
                new ServerData("Phone World",address,ServerData.Type.LAN),false,null);
    }
    @Override public void tick() {
        String proxyStatus=WorldVersionProxy.status;
        if (translating && (proxyStatus.startsWith("Translator failed") || proxyStatus.startsWith("Translator setup failed")
                || proxyStatus.startsWith("Close ViaProxy account setup"))) {
            translating=false;
            WorldService.leaveGuest();
            WorldVersionProxy.status=proxyStatus;
        }
        if (!lastCode.equals(WorldService.code()) || !lastStatus.equals(WorldService.status()) || !lastProxy.equals(WorldVersionProxy.status) || lastHosting!=WorldService.hosting()) init();
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        PhoneStyle.panel(g,x,y,w,h);
        label(g,"World",y+38,0xffffffff);
        if (WorldService.hosting()) {
            String c=WorldService.code();
            label(g,c.isEmpty()?"Creating invite…":c.substring(0,16),y+119,0xffb7bdc9);
            if (c.length()==32) label(g,c.substring(16),y+130,0xffb7bdc9);
        }
        String status=translating || !WorldVersionProxy.status.isEmpty()?WorldVersionProxy.status:WorldService.status();
        if (!status.isEmpty()) label(g,status,y+181,0xffffb454);
        super.extractRenderState(g,mx,my,dt);
    }
    @Override public void removed() {
        if (translating && !connecting) { translating=false; WorldService.leaveGuest(); }
        super.removed();
    }
}
