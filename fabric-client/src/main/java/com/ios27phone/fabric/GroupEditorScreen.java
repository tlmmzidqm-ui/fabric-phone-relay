package com.ios27phone.fabric;

import com.ios27phone.core.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import java.util.*;

final class GroupEditorScreen extends DeviceScreen {
    private final String id, owner;
    private final Set<String> members=new LinkedHashSet<>(), admins=new LinkedHashSet<>();
    private String name="", status="";
    private EditBox field;
    private int page;
    private String confirm="";
    private final boolean creating;
    GroupEditorScreen(Screen previous,GroupProfile group) {
        super("Group",previous);
        creating=group==null;
        id=group==null?UUID.randomUUID().toString():group.id;
        owner=group==null?Ios27PhoneMod.IDENTITY.phoneNumber10:group.owner;
        if (group==null) { members.add(owner); admins.add(owner); }
        else { name=group.name; members.addAll(group.members); admins.addAll(group.admins); }
    }
    private boolean exists() { return GroupService.groups.containsKey(id); }
    private boolean editable() { return creating || (exists() && GroupService.groups.get(id).admin(Ios27PhoneMod.IDENTITY.phoneNumber10)); }
    private void remember() { if (field!=null) name=field.getValue().trim(); }
    @Override protected void init() {
        clearWidgets(); layout(); int bx=left(),bw=wide();
        button("‹ Back",bx,y+14,60,18,this::onClose);
        boolean compact=h<250;
        field=field("Group name",name,bx,y+(compact?34:50),bw,40); field.setEditable(editable());
        if (editable()) button("Save group",bx,y+(compact?56:74),bw,20,()->{
            remember();
            if (name.isBlank() || members.size()<2 || members.size()>16) { status="Enter a name and 2–16 members"; return; }
            if (GroupService.update(id,name,members,admins,creating)) onClose();
            else status="Connect to the relay first";
        });
        Map<String,String> choices=new TreeMap<>();
        for (ContactProfile p:Ios27PhoneMod.profiles().values()) if (p.isSavedContact()) choices.put(p.phoneNumber10,p.customName);
        for (String p:members) choices.putIfAbsent(p,Ios27PhoneMod.name(p));
        choices.remove(Ios27PhoneMod.IDENTITY.phoneNumber10);
        var list=new ArrayList<>(choices.keySet());
        int row=compact?21:25, start=compact?79:101;
        int count=Math.max(1,compact?(h-132)/row:(h-166)/row);
        page=Math.min(page,Math.max(0,(list.size()-1)/count));
        for (int i=0;i<count && page*count+i<list.size();i++) {
            String p=list.get(page*count+i), label=choices.get(p);
            int yy=y+start+i*row;
            String prefix=members.contains(p)?"✓ ":"+ ";
            button(prefix+PhoneStyle.fit(font,label,bw-57),bx,yy,bw-42,21,()->{
                if (!editable() || p.equals(owner)) return;
                remember();
                if (members.contains(p)) { members.remove(p); admins.remove(p); }
                else if (members.size()<16) members.add(p);
                init();
            });
            if (members.contains(p)) button(admins.contains(p)?"Admin":"Make",bx+bw-40,yy,40,21,()->{
                if (!editable() || p.equals(owner)) return;
                remember(); if (!admins.remove(p)) admins.add(p); init();
            });
        }
        if (list.size()>count) {
            button("‹",bx,y+h-(compact?43:60),bw/2-2,18,()->{remember();page=Math.max(0,page-1);init();});
            button("›",bx+bw/2+2,y+h-(compact?43:60),bw/2-2,18,()->{remember();page=Math.min((list.size()-1)/count,page+1);init();});
        }
        if (exists()) {
            boolean canDelete=editable(), canLeave=!owner.equals(Ios27PhoneMod.IDENTITY.phoneNumber10);
            if (canDelete || canLeave) {
                String action=canDelete?"group_delete":"group_leave", text=canDelete?"Delete group":"Leave group";
                button(confirm.equals(action)?"Confirm "+text:text,bx,y+h-(compact?23:34),compact && canDelete && canLeave?bw/2-2:bw,21,()->destructive(action));
            }
            if (canDelete && canLeave) button("Leave",compact?bx+bw/2+2:bx,y+h-(compact?23:83),compact?bw/2-2:bw,18,()->{
                destructive("group_leave");
            });
        }
    }
    private void destructive(String action) {
        if (!confirm.equals(action)) { remember(); confirm=action; status="Repeat to confirm"; init(); return; }
        GroupService.action(action,id); onClose();
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        PhoneStyle.panel(g,x,y,w,h); label(g,exists()?"Group members":"New group",y+(h<250?22:35),0xffffffff);
        if (!status.isEmpty()) label(g,status,y+h-45,0xffffb454);
        super.extractRenderState(g,mx,my,dt);
    }
}
