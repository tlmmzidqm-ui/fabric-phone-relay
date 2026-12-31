package com.ios27phone.fabric;

import com.ios27phone.core.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

final class ContactEditorScreen extends DeviceScreen {
    private final String id;
    private String status="";
    private EditBox name, number;
    private boolean wasBlocked;
    private boolean actions;
    private boolean confirmDelete;
    ContactEditorScreen(Screen previous,String id) { super("Contact",previous); this.id=id; }
    @Override protected void init() {
        clearWidgets(); layout();
        ContactProfile p=id==null?null:Ios27PhoneMod.profiles().get(id);
        int bx=left(), bw=wide();
        button("‹ Back",bx,y+14,60,18,this::onClose);
        if (id!=null && h<250 && actions) {
            button("Message",bx,y+50,bw,20,()->minecraft.gui.setScreen(new ConversationScreen(this,id,false)));
            button("Call",bx,y+72,bw,20,()->{Ios27PhoneMod.call(id); PhoneScreen.open(minecraft);});
            wasBlocked=GroupService.blocked.contains(id);
            button(wasBlocked?"Unblock":"Block",bx,y+94,bw,20,()->{
                status=GroupService.block(id,!GroupService.blocked.contains(id))?"Saved on device":"Could not save";
            });
            button("Edit contact",bx,y+116,bw,20,()->{actions=false;init();});
            button(confirmDelete?"Confirm delete":"Delete contact",bx,y+138,bw,20,this::deleteContact);
            return;
        }
        name=field("Contact name",p==null?"":p.customName,bx,y+55,bw,32);
        number=field("10-digit number",id==null?"":id,bx,y+80,bw,10);
        button("Save contact",bx,y+108,bw,21,()->{
            String n=number.getValue().trim();
            if (!PhoneNumbers.valid(n) || n.equals(Ios27PhoneMod.IDENTITY.phoneNumber10) || (id!=null && !id.equals(n))) {
                status="Enter a valid number"; return;
            }
            ContactProfile cp=Ios27PhoneMod.profiles().getOrDefault(n,new ContactProfile());
            cp.phoneNumber10=n; cp.customName=name.getValue().isBlank()?n:name.getValue().trim(); cp.savedContact=true;
            if (Ios27PhoneMod.save(cp)) { Ios27PhoneMod.subscribe(); Ios27PhoneMod.REVISION++; onClose(); }
            else status="Could not save contact";
        });
        if (id!=null && h<250) button("Contact actions",bx,y+132,bw,20,()->{actions=true;init();});
        else if (id!=null) {
            button("Message",bx,y+134,bw,21,()->minecraft.gui.setScreen(new ConversationScreen(this,id,false)));
            button("Call",bx,y+160,bw,21,()->{Ios27PhoneMod.call(id); PhoneScreen.open(minecraft);});
            wasBlocked=GroupService.blocked.contains(id);
            button(wasBlocked?"Unblock":"Block",bx,y+186,bw,21,()->{
                status=GroupService.block(id,!GroupService.blocked.contains(id))?"Request sent":"Relay offline";
            });
            button(confirmDelete?"Confirm delete":"Delete contact",bx,y+212,bw,21,this::deleteContact);
        }
    }
    private void deleteContact() {
        if (!confirmDelete) { confirmDelete=true; init(); return; }
        ContactProfile p=Ios27PhoneMod.profiles().get(id);
        if (p==null) { onClose(); return; }
        p.savedContact=false; p.customName=id;
        if (Ios27PhoneMod.save(p)) { Ios27PhoneMod.subscribe(); Ios27PhoneMod.REVISION++; onClose(); }
        else { p.savedContact=true; status="Could not delete contact"; confirmDelete=false; init(); }
    }
    @Override public void tick() {
        if (id!=null && name!=null && !actions && wasBlocked!=GroupService.blocked.contains(id)) {
            String n=name.getValue(); init(); name.setValue(n);
        }
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        PhoneStyle.panel(g,x,y,w,h); label(g,id==null?"New contact":"Contact",y+37,0xffffffff);
        if (!status.isEmpty()) label(g,status,y+h-30,0xffffb454);
        super.extractRenderState(g,mx,my,dt);
    }
}
