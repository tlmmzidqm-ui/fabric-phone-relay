package com.ios27phone.fabric;

import com.ios27phone.core.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import java.util.*;

final class ConversationScreen extends DeviceScreen {
    private final String id;
    private final boolean group;
    private String draft="", status="";
    private EditBox input;
    private int page;
    private long revision;
    ConversationScreen(Screen previous,String id,boolean group) { super("Conversation",previous); this.id=id; this.group=group; }
    private String title() { return group?GroupService.label(id):Ios27PhoneMod.name(id); }
    private List<ContactProfile.ChatMessage> messages() {
        if (group) {
            GroupProfile g=GroupService.groups.get(id); return g==null?List.of():g.messages;
        }
        ContactProfile p=Ios27PhoneMod.profiles().get(id); return p==null?List.of():p.messages;
    }
    private void send() {
        if (group && !GroupService.groups.containsKey(id)) {
            status="Group unavailable"; return;
        }
        String text=input.getValue().trim();
        boolean ok=group?GroupService.message(id,text):Ios27PhoneMod.sendMessage(id,text);
        if (!ok) { status="Check connection or message"; return; }
        draft=""; page=0; status=""; init();
    }
    @Override protected void init() {
        clearWidgets(); layout(); revision=Ios27PhoneMod.REVISION;
        int bx=left(), bw=wide();
        button("‹ Back",bx,y+14,60,18,this::onClose);
        if (group && GroupService.groups.containsKey(id)) {
            button("Group",bx+bw-55,y+14,55,18,()->{
                draft=input.getValue();
                if (GroupService.groups.containsKey(id)) minecraft.gui.setScreen(new GroupEditorScreen(this,GroupService.groups.get(id)));
            });
            button("Call",bx+64,y+14,bw-123,18,()->{
                if (Ios27PhoneMod.ISLAND.activeCallId.isEmpty()) { GroupService.call(id); PhoneScreen.open(minecraft); }
            });
        }
        List<ContactProfile.ChatMessage> history=messages();
        int count=Math.max(1,(h-151)/42);
        page=Math.min(page,Math.max(0,(history.size()-1)/count));
        boolean changed=false;
        for (int i=0;i<count;i++) {
            int index=history.size()-1-page*count-i;
            if (index<0) break;
            var m=history.get(index);
            String who=m.outgoing?"You":Ios27PhoneMod.name(m.senderPhone);
            if (!m.outgoing && Boolean.FALSE.equals(m.read)) {
                ActivityService.markRead(m,group?id:""); changed=true;
            }
            addRenderableWidget(new ChatBubbleButton(m,who,bx,y+54+(count-1-i)*42,bw,()->{
                draft=input.getValue(); minecraft.gui.setScreen(new MessageDetailScreen(this,m));
            }));
        }
        if (changed) {
            if (group) { try { Ios27PhoneMod.STORAGE.saveGroup(GroupService.groups.get(id)); } catch (Exception ignored) {} }
            else {
                var p=Ios27PhoneMod.profiles().get(id); if (p!=null) Ios27PhoneMod.save(p);
            }
            Ios27PhoneMod.REVISION++; revision=Ios27PhoneMod.REVISION;
            ActivityService.flushReads();
        }
        if (history.size()>count) {
            button("Older",bx,y+h-77,bw/2-2,18,()->{draft=input.getValue(); page=Math.min((history.size()-1)/count,page+1); init();});
            button("Newer",bx+bw/2+2,y+h-77,bw/2-2,18,()->{draft=input.getValue(); page=Math.max(0,page-1); init();});
        }
        input=field("Message",draft,bx,y+h-53,bw,1000);
        button("Send",bx,y+h-30,bw,21,this::send);
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if (input!=null && input.isFocused() && e.key()==InputConstants.KEY_RETURN) { send(); return true; }
        return super.keyPressed(e);
    }
    @Override public void tick() {
        if (group && !GroupService.groups.containsKey(id)) { onClose(); return; }
        if (revision!=Ios27PhoneMod.REVISION && input!=null) { draft=input.getValue(); init(); }
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        PhoneStyle.panel(g,x,y,w,h);
        g.fillGradient(x+3,y+20,x+w-3,y+h-18,0xff18243a,0xff251b36);
        g.fill(x+w/2-22,y+6,x+w/2+22,y+10,0xff050506);
        label(g,title(),y+38,0xffffffff);
        if (!status.isEmpty()) label(g,status,y+h-88,0xffffb454);
        super.extractRenderState(g,mx,my,dt);
    }
}
