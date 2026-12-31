package com.ios27phone.fabric;

import com.ios27phone.core.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.components.EditBox;
import java.util.*;

public final class PhoneScreen extends DeviceScreen {
    private enum Tab { PHONE, MESSAGES, CONTACTS, SETTINGS }
    private Tab tab=Tab.PHONE;
    private boolean dial;
    private String number="", status="";
    private int page;
    private EditBox dialBox;
    private long revision;
    private DynamicIslandState.Mode lastMode;
    private List<ContactProfile> contacts=List.of();
    private List<GroupProfile> groups=List.of();
    private record ThreadItem(String id,String title,boolean group,List<ContactProfile.ChatMessage> messages) {
        long latest() { return messages.isEmpty()?0:messages.get(messages.size()-1).timestampMs; }
    }
    private PhoneScreen(Screen previous) { super("Phone",previous); }
    public static void open(Minecraft client) {
        if (client==null) return;
        Screen old=client.gui.screen();
        if (old instanceof PhoneScreen p) { p.tab=Tab.PHONE; p.dial=false; p.page=0; p.init(); return; }
        if (old instanceof SetupScreen) old=client.level==null?new TitleScreen():null;
        if (!Ios27PhoneMod.ISLAND.activeCallId.isEmpty()) client.gui.setScreen(new PhoneScreen(old));
        else {
            ActivityService.summary();
            client.gui.setScreen(new LauncherScreen(old));
        }
    }
    static PhoneScreen create(Screen previous,String app) {
        PhoneScreen p=new PhoneScreen(previous);
        p.tab=Tab.valueOf(app); p.page=0;
        return p;
    }
    static void app(Screen previous,String app) {
        Minecraft.getInstance().gui.setScreen(create(previous,app));
    }
    private void switchTab(Tab t) {
        tab=t; page=0; dial=false; status="";
        if (t==Tab.PHONE && Ios27PhoneMod.ISLAND.activeCallId.isEmpty()) Ios27PhoneMod.CALL_RESULT="";
        init();
    }
    private void screen(Screen next) { minecraft.gui.setScreen(next); }
    private void call(String phone) {
        Ios27PhoneMod.call(phone); tab=Tab.PHONE; dial=false; page=0;
        if (Ios27PhoneMod.ISLAND.activeCallId.isEmpty()) status="Check the number and relay connection";
        init();
    }
    private void conversation(String id,boolean group) { screen(new ConversationScreen(this,id,group)); }
    @Override protected void init() {
        clearWidgets(); layout(); dialBox=null;
        revision=Ios27PhoneMod.REVISION; lastMode=Ios27PhoneMod.ISLAND.mode;
        contacts=new ArrayList<>(Ios27PhoneMod.profiles().values());
        contacts.removeIf(p->!p.isSavedContact());
        contacts.sort(Comparator.comparing(p->p.customName==null?p.phoneNumber10:p.customName,String.CASE_INSENSITIVE_ORDER));
        groups=new ArrayList<>(GroupService.groups.values());
        groups.sort(Comparator.comparing(g->g.name,String.CASE_INSENSITIVE_ORDER));
        int bx=left(), bw=wide(), bottom=y+h-32;
        button("×",x+w-29,y+12,18,16,this::onClose);
        boolean inCall=tab==Tab.PHONE && (!Ios27PhoneMod.ISLAND.activeCallId.isEmpty() || !Ios27PhoneMod.CALL_RESULT.isEmpty());
        if (inCall) { callControls(); return; }
        button("Copy #",x+w-83,y+12,49,16,()->{
            minecraft.keyboardHandler.setClipboard(Ios27PhoneMod.IDENTITY.phoneNumber10);
            Ios27PhoneMod.ISLAND.showNotification("Number copied",Ios27PhoneMod.IDENTITY.phoneNumber10,3500);
        });
        int tw=bw/4;
        for (Tab t:Tab.values()) button(t.name().substring(0,1)+t.name().substring(1).toLowerCase(Locale.ROOT),
                bx+t.ordinal()*tw,bottom,tw-1,20,()->switchTab(t));
        if (tab==Tab.PHONE && dial) {
            var box=field("10-digit number",number,bx,y+47,bw,10); dialBox=box;
            int kw=(bw-4)/3;
            boolean compact=h<250;
            int keyTop=compact?68:73, keyHeight=compact?14:20, keyStep=compact?14:22;
            String[] keys={"1","2","3","4","5","6","7","8","9","Clear","0","Delete"};
            for (int i=0;i<keys.length;i++) {
                String k=keys[i];
                button(k,bx+(i%3)*(kw+2),y+keyTop+(i/3)*keyStep,kw,keyHeight,()->{
                    number=box.getValue();
                    if (k.equals("Clear")) number="";
                    else if (k.equals("Delete")) number=number.isEmpty()?"":number.substring(0,number.length()-1);
                    else if (number.length()<10) number+=k;
                    init();
                });
            }
            button("Call",bx,y+(compact?124:165),bw,compact?14:22,()->call(box.getValue().trim()));
            if (!compact) button("Contacts",bx,y+191,bw,20,()->{ dial=false; page=0; init(); });
        } else if (tab==Tab.MESSAGES) {
            button("New group",bx,y+45,bw,20,()->screen(new GroupEditorScreen(this,null)));
            List<ThreadItem> threads=new ArrayList<>();
            for (var p:Ios27PhoneMod.profiles().values()) if (!p.messages.isEmpty() || p.isSavedContact())
                threads.add(new ThreadItem(p.phoneNumber10,Ios27PhoneMod.name(p.phoneNumber10),false,p.messages));
            for (var g:groups) threads.add(new ThreadItem(g.id,g.name,true,g.messages));
            threads.sort(Comparator.comparingLong(ThreadItem::latest).reversed().thenComparing(ThreadItem::title,String.CASE_INSENSITIVE_ORDER));
            int count=Math.max(1,(h-136)/36);
            page=Math.min(page,Math.max(0,(threads.size()-1)/count));
            for (int i=0;i<count && page*count+i<threads.size();i++) {
                var t=threads.get(page*count+i);
                addRenderableWidget(new ConversationRowButton(t.title(),t.messages(),t.group(),bx,y+70+i*36,bw,
                        ()->conversation(t.id(),t.group())));
            }
            if (threads.size()>count) {
                button("‹",bx,y+h-56,bw/2-2,19,()->{page=Math.max(0,page-1);init();});
                button("›",bx+bw/2+2,y+h-56,bw/2-2,19,()->{page=Math.min((threads.size()-1)/count,page+1);init();});
            }
        } else if (tab==Tab.PHONE || tab==Tab.CONTACTS) {
            if (tab==Tab.PHONE) button("Keypad",bx,y+45,bw,20,()->{dial=true; page=0; init();});
            if (tab==Tab.CONTACTS) button("Add contact",bx,y+45,bw,20,()->screen(new ContactEditorScreen(this,null)));
            int total=contacts.size();
            int row=tab==Tab.CONTACTS?29:23;
            int count=Math.max(1,(h-136)/row);
            page=Math.min(page,Math.max(0,(total-1)/count));
            for (int i=0;i<count && page*count+i<total;i++) {
                int idx=page*count+i, yy=y+70+i*row;
                ContactProfile p=contacts.get(idx);
                Runnable action=()->{
                    if (tab==Tab.PHONE) call(p.phoneNumber10);
                    else screen(new ContactEditorScreen(this,p.phoneNumber10));
                };
                if (tab==Tab.CONTACTS) addRenderableWidget(new ContactRowButton(p,bx,yy,bw,action));
                else button(p.customName==null?p.phoneNumber10:p.customName,bx,yy,bw,21,action);
            }
            if (total>count) {
                int py=y+h-56;
                button("‹",bx,py,bw/2-2,19,()->{page=Math.max(0,page-1); init();});
                button("›",bx+bw/2+2,py,bw/2-2,19,()->{page=Math.min((total-1)/count,page+1); init();});
            }
        } else if (tab==Tab.SETTINGS) {
            if (h<250) {
                if (page==0) {
                    button("Copy my number",bx,y+43,bw,20,()->minecraft.keyboardHandler.setClipboard(Ios27PhoneMod.IDENTITY.phoneNumber10));
                    button("Phone key: "+PhoneKeys.OPEN.getTranslatedKeyMessage().getString(),bx,y+65,bw,20,()->screen(new KeyCaptureScreen(this)));
                    button("Blocked numbers",bx,y+87,bw,20,()->screen(new BlockedScreen(this)));
                    button("Display settings",bx,y+109,bw,20,()->screen(new DisplaySettingsScreen(this)));
                } else {
                    button("Test audio",bx,y+43,bw,20,()->{
                        if (Ios27PhoneMod.ISLAND.activeCallId.isEmpty()) Ios27PhoneMod.AUDIO.test(Ios27PhoneMod.IDENTITY.micDevice,Ios27PhoneMod.IDENTITY.speakerDevice,s->status=s);
                    });
                    button("Set up audio / relay",bx,y+65,bw,20,()->{if (Ios27PhoneMod.ISLAND.activeCallId.isEmpty()) SetupScreen.open(minecraft);});
                    button("Updates",bx,y+87,bw,20,()->screen(new UpdateSettingsScreen(this)));
                }
                button(page==0?"More settings ›":"‹ Previous",bx,y+110,bw,20,()->{page=1-page;init();});
                return;
            }
            button("Copy my number",bx,y+45,bw,22,()->{
                minecraft.keyboardHandler.setClipboard(Ios27PhoneMod.IDENTITY.phoneNumber10); status="Number copied";
            });
            button("Phone key: "+PhoneKeys.OPEN.getTranslatedKeyMessage().getString(),bx,y+72,bw,22,()->screen(new KeyCaptureScreen(this)));
            button("Test audio devices",bx,y+99,bw,22,()->{
                if (!Ios27PhoneMod.ISLAND.activeCallId.isEmpty()) { status="End the call first"; return; }
                Ios27PhoneMod.AUDIO.test(Ios27PhoneMod.IDENTITY.micDevice,Ios27PhoneMod.IDENTITY.speakerDevice,s->status=s);
            });
            button("Set up audio / relay",bx,y+126,bw,22,()->{
                if (Ios27PhoneMod.ISLAND.activeCallId.isEmpty()) SetupScreen.open(minecraft);
            });
            button("Blocked numbers",bx,y+153,bw,22,()->screen(new BlockedScreen(this)));
            button("Display settings",bx,y+178,bw,20,()->screen(new DisplaySettingsScreen(this)));
            button("Updates",bx,y+202,bw,20,()->screen(new UpdateSettingsScreen(this)));
        }
    }
    private void callControls() {
        int bx=left(), bw=wide();
        var mode=Ios27PhoneMod.ISLAND.mode;
        if (Ios27PhoneMod.ISLAND.activeCallId.isEmpty()) {
            button("Done",bx,y+h-55,bw,24,()->{Ios27PhoneMod.CALL_RESULT=""; init();}); return;
        }
        button("FaceTime",bx,y+h-116,bw,24,()->screen(new FaceTimeScreen(this)));
        if (mode==DynamicIslandState.Mode.INCOMING_CALL) {
            button("Accept",bx,y+h-86,bw,25,()->{Ios27PhoneMod.answer(); init();});
            button("Decline",bx,y+h-55,bw,25,()->{Ios27PhoneMod.hangup(); init();});
        } else {
            if (mode==DynamicIslandState.Mode.ACTIVE_CALL)
                button(Ios27PhoneMod.ISLAND.muted?"Unmute":"Mute",bx,y+h-86,bw,25,()->{
                    Ios27PhoneMod.ISLAND.muted=!Ios27PhoneMod.ISLAND.muted; init();
                });
            button("End call",bx,y+h-55,bw,25,()->{Ios27PhoneMod.hangup(); init();});
        }
    }
    @Override public void tick() {
        if (lastMode!=Ios27PhoneMod.ISLAND.mode || revision!=Ios27PhoneMod.REVISION) {
            if (dialBox!=null) number=dialBox.getValue();
            if (!Ios27PhoneMod.ISLAND.activeCallId.isEmpty()) { tab=Tab.PHONE; dial=false; }
            init();
        }
    }
    @Override protected void renderContent(GuiGraphicsExtractor g,int mx,int my,float dt) {
        PhoneStyle.panel(g,x,y,w,h);
        boolean call=tab==Tab.PHONE && (!Ios27PhoneMod.ISLAND.activeCallId.isEmpty() || !Ios27PhoneMod.CALL_RESULT.isEmpty());
        if (call) {
            String peer=Ios27PhoneMod.ISLAND.peerPhone10;
            String title=peer.isEmpty()?Ios27PhoneMod.CALL_RESULT:Ios27PhoneMod.name(peer);
            String state=peer.isEmpty()?"":switch(Ios27PhoneMod.ISLAND.mode) {
                case INCOMING_CALL -> "Incoming call";
                case OUTGOING_CALL -> "Calling…";
                case ACTIVE_CALL -> "Connected";
                default -> "";
            };
            int cy=y+Math.max(46,(h-140)/3), cx=x+w/2;
            if (h<260) {
                g.centeredText(font,PhoneStyle.fit(font,title,w-24),cx,y+45,0xffffffff);
                g.centeredText(font,state,cx,y+59,0xffb7bdc9);
                super.renderContent(g,mx,my,dt); return;
            }
            for (int r=0;r<24;r++) {
                int half=(int)Math.sqrt(24*24-(r-24)*(r-24));
                g.fill(cx-half,cy+r,cx+half,cy+r+1,0xff3975bd);
                if (r>0) g.fill(cx-half,cy+48-r,cx+half,cy+49-r,0xff3975bd);
            }
                g.centeredText(font,PhoneStyle.fit(font,title,w-24),cx,cy+59,0xffffffff);
            g.centeredText(font,state,cx,cy+74,0xffb7bdc9);
        } else {
            label(g,tab==Tab.PHONE && dial?"Keypad":tab.name().substring(0,1)+tab.name().substring(1).toLowerCase(Locale.ROOT),y+23,0xffffffff);
            if (tab==Tab.SETTINGS && h>=250) label(g,"Number: "+Ios27PhoneMod.IDENTITY.phoneNumber10,y+231,0xffb7bdc9);
            if (!status.isEmpty()) label(g,status,y+h-45,0xffffb454);
        }
        super.renderContent(g,mx,my,dt);
    }
}
