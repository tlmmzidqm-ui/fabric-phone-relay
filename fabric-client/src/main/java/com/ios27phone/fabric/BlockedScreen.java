package com.ios27phone.fabric;

import com.ios27phone.core.PhoneNumbers;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import java.util.*;

final class BlockedScreen extends DeviceScreen {
    private int page;
    private EditBox number;
    private String status="";
    BlockedScreen(Screen previous) { super("Blocked numbers",previous); }
    @Override protected void init() {
        clearWidgets(); layout(); int bx=left(),bw=wide();
        button("‹ Back",bx,y+14,60,18,this::onClose);
        number=field("10-digit number","",bx,y+55,bw,10);
        button("Block number",bx,y+80,bw,21,()->{
            if (PhoneNumbers.valid(number.getValue())) status=GroupService.block(number.getValue(),true)?"Saved on device":"Could not save";
            else status="Enter 10 digits";
        });
        var list=new ArrayList<>(GroupService.blocked); Collections.sort(list);
        int count=Math.max(1,(h-155)/23); page=Math.min(page,Math.max(0,(list.size()-1)/count));
        for (int i=0;i<count && page*count+i<list.size();i++) {
            String n=list.get(page*count+i);
            button("Unblock "+n,bx,y+108+i*23,bw,21,()->{status=GroupService.block(n,false)?"Saved on device":"Could not save";});
        }
        if (list.size()>count) {
            button("‹",bx,y+h-27,bw/2-2,20,()->{page=Math.max(0,page-1); init();});
            button("›",bx+bw/2+2,y+h-27,bw/2-2,20,()->{page=Math.min((list.size()-1)/count,page+1); init();});
        }
    }
    @Override public void tick() { if (tickRevision!=Ios27PhoneMod.REVISION) { tickRevision=Ios27PhoneMod.REVISION; init(); } }
    private long tickRevision;
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        PhoneStyle.panel(g,x,y,w,h); label(g,"Blocked numbers",y+37,0xffffffff);
        if (!status.isEmpty()) label(g,status,y+h-40,0xffffb454);
        super.extractRenderState(g,mx,my,dt);
    }
}
