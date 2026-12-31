package com.ios27phone.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import com.ios27phone.core.DynamicIslandState;
import com.ios27phone.core.PhoneNumbers;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

final class FaceTimeScreen extends DeviceScreen {
    private static final Identifier TEXTURE=Identifier.fromNamespaceAndPath("ios27phone","facetime_remote");
    private static final Identifier LOCAL_TEXTURE=Identifier.fromNamespaceAndPath("ios27phone","facetime_local");
    private DynamicTexture texture, localTexture;
    private long frameTime, localFrameTime;
    private int imageW,imageH,localW,localH,previewY,previewH;
    private EditBox number;
    private String draft="",status="",lastId="";
    private DynamicIslandState.Mode lastState;
    FaceTimeScreen(Screen previous) { super("FaceTime",previous); }
    @Override protected void layout() {
        w=Math.min(360,width-10); h=Math.min(350,height-8); x=(width-w)/2; y=(height-h)/2;
    }
    @Override protected void init() {
        if (number!=null) draft=number.getValue();
        number=null; clearWidgets(); layout();
        var state=Ios27PhoneMod.ISLAND.mode;
        lastState=state; lastId=Ios27PhoneMod.ISLAND.activeCallId;
        button("‹ Back",left(),y+14,60,18,this::onClose);
        if (lastId.isEmpty()) {
            number=field("10-digit number",draft,left(),y+64,wide(),10);
            button("Call",left(),y+90,wide(),22,()->{
                String n=number.getValue().trim();
                if (!PhoneNumbers.valid(n)) { status="Enter a 10-digit number"; return; }
                Ios27PhoneMod.call(n);
                if (Ios27PhoneMod.ISLAND.activeCallId.isEmpty()) status="Unable to start call";
                init();
            });
            int i=0;
            for (var p:Ios27PhoneMod.profiles().values()) {
                if (!p.isSavedContact() || i>=Math.max(0,(h-135)/24)) continue;
                button(p.customName==null?p.phoneNumber10:p.customName,left(),y+122+i*24,wide(),21,()->{
                    draft=p.phoneNumber10; number.setValue(draft);
                }); i++;
            }
            return;
        }
        if (state==DynamicIslandState.Mode.INCOMING_CALL) {
            button("Accept",left(),y+75,wide(),22,()->{Ios27PhoneMod.answer();init();});
            button("Decline",left(),y+102,wide(),22,()->{Ios27PhoneMod.hangup();init();}); return;
        }
        if (state==DynamicIslandState.Mode.OUTGOING_CALL) {
            button("Cancel call",left(),y+75,wide(),22,()->{Ios27PhoneMod.hangup();init();}); return;
        }
        previewY=y+49; previewH=Math.max(20,Math.min(145,(h-116)/2));
        int controls=previewY+previewH+9, bw=(wide()-6)/3;
        var mode=FaceTimeService.mode();
        if (FaceTimeService.active()) {
            button(mode==FaceTimeService.Mode.FRONT?"Front ✓":"Front",left(),controls,bw,20,()->toggle(FaceTimeService.Mode.FRONT));
            button(mode==FaceTimeService.Mode.BACK?"Back ✓":"Back",left()+bw+3,controls,bw,20,()->toggle(FaceTimeService.Mode.BACK));
            button(mode==FaceTimeService.Mode.SPECTATE?"Spectate ✓":"Spectate",left()+2*(bw+3),controls,bw,20,()->toggle(FaceTimeService.Mode.SPECTATE));
        }
        button("FPS: "+FaceTimeService.fps(),left(),controls+24,wide()/2-2,20,()->{
            FaceTimeService.cycleFps(); init();
        });
        button(Ios27PhoneMod.ISLAND.muted?"Unmute":"Mute",left()+wide()/2+2,controls+24,wide()/2-2,20,()->{
            Ios27PhoneMod.ISLAND.muted=!Ios27PhoneMod.ISLAND.muted; init();
        });
        button("End call",left(),controls+48,wide()/2-2,20,()->{Ios27PhoneMod.hangup();init();});
        if (mode!=FaceTimeService.Mode.OFF && FaceTimeService.active())
            button("Camera off",left()+wide()/2+2,controls+48,wide()/2-2,20,()->{FaceTimeService.setMode(FaceTimeService.Mode.OFF);init();});
        else if (minecraft.level!=null)
            button("Return to game",left()+wide()/2+2,controls+48,wide()/2-2,20,()->minecraft.gui.setScreen(null));
        if (mode!=FaceTimeService.Mode.OFF && minecraft.level!=null)
            button("Return to game",left(),controls+72,wide(),18,()->minecraft.gui.setScreen(null));
    }
    private void toggle(FaceTimeService.Mode choice) {
        FaceTimeService.setMode(FaceTimeService.mode()==choice?FaceTimeService.Mode.OFF:choice); init();
    }
    private void uploadFrames() {
        FaceTimeService.Remote r=FaceTimeService.remote();
        if (r!=null && r.time()!=frameTime) {
            frameTime=r.time();
            try (NativeImage img=FrameDecoder.decode(r.bytes())) {
                int iw=img.getWidth(), ih=img.getHeight();
                if (iw>0 && ih>0 && iw<=1280 && ih<=720) {
                    if (texture==null || imageW!=iw || imageH!=ih) {
                        releaseRemote(); imageW=iw; imageH=ih; texture=new DynamicTexture("ios27phone facetime",iw,ih,false);
                        minecraft.getTextureManager().register(TEXTURE,texture);
                    }
                    texture.getPixels().copyFrom(img); texture.upload();
                }
            } catch (Exception ignored) {}
        }
        FaceTimeService.Remote loc=FaceTimeService.local();
        if (loc!=null && loc.time()!=localFrameTime) {
            localFrameTime=loc.time();
            try (NativeImage img=FrameDecoder.decode(loc.bytes())) {
                int iw=img.getWidth(), ih=img.getHeight();
                if (iw>0 && ih>0 && iw<=1280 && ih<=720) {
                    if (localTexture==null || localW!=iw || localH!=ih) {
                        releaseLocal(); localW=iw; localH=ih; localTexture=new DynamicTexture("ios27phone facetime local",iw,ih,false);
                        minecraft.getTextureManager().register(LOCAL_TEXTURE,localTexture);
                    }
                    localTexture.getPixels().copyFrom(img); localTexture.upload();
                }
            } catch (Exception ignored) {}
        }
    }
    @Override public void tick() {
        var s=Ios27PhoneMod.ISLAND;
        if (lastState!=s.mode || !lastId.equals(s.activeCallId)) init();
    }
    @Override protected void renderContent(GuiGraphicsExtractor g,int mx,int my,float dt) {
        uploadFrames();
        PhoneStyle.panel(g,x,y,w,h);
        var s=Ios27PhoneMod.ISLAND;
        if (s.activeCallId.isEmpty()) label(g,"FaceTime",y+36,0xffffffff);
        if (!s.activeCallId.isEmpty()) {
            label(g,Ios27PhoneMod.name(s.peerPhone10),y+36,0xffb7bdc9);
            if (s.mode==DynamicIslandState.Mode.ACTIVE_CALL) {
                var r=FaceTimeService.remote();
                var loc=FaceTimeService.local();
                int boxW=wide();
                long now=System.currentTimeMillis();
                boolean hasRemote=r!=null && texture!=null && now-r.time()<5000;
                boolean hasLocal=loc!=null && localTexture!=null && now-loc.time()<5000;
                g.fill(left(),previewY,left()+boxW,previewY+previewH,0xff08090b);
                if (hasRemote) {
                    int dw=Math.min(boxW,previewH*imageW/imageH), dh=Math.min(previewH,boxW*imageH/imageW);
                    g.blit(RenderPipelines.GUI_TEXTURED,TEXTURE,left()+(boxW-dw)/2,previewY+(previewH-dh)/2,0f,0f,dw,dh,imageW,imageH,imageW,imageH);
                    if (hasLocal) {
                        int pw=Math.max(48,boxW/4), ph=Math.max(28,pw*localH/localW);
                        int px=left()+boxW-pw-4, py=previewY+previewH-ph-4;
                        g.fill(px-1,py-1,px+pw+1,py+ph+1,0xffffffff);
                        g.blit(RenderPipelines.GUI_TEXTURED,LOCAL_TEXTURE,px,py,0f,0f,pw,ph,localW,localH,localW,localH);
                    }
                } else if (hasLocal) {
                    int dw=Math.min(boxW,previewH*localW/localH), dh=Math.min(previewH,boxW*localH/localW);
                    g.blit(RenderPipelines.GUI_TEXTURED,LOCAL_TEXTURE,left()+(boxW-dw)/2,previewY+(previewH-dh)/2,0f,0f,dw,dh,localW,localH,localW,localH);
                    g.centeredText(font,"Your camera preview",x+w/2,previewY+previewH-12,0xffe0e7ff);
                } else g.centeredText(font,"Waiting for video",x+w/2,previewY+previewH/2-4,0xffb7bdc9);
                String text=FaceTimeService.status();
                if (!GroupService.activeGroup.isEmpty()) text="Video is available on direct calls";
                boolean gameView=FaceTimeService.mode()!=FaceTimeService.Mode.OFF;
                if (gameView) text+=" · Return to game to stream";
                if (!text.isEmpty()) label(g,text,y+h-(gameView?26:16),0xffb7bdc9);
                if (gameView) label(g,"Game view includes HUD and chat",y+h-15,0xffffb454);
            }
        } else if (!status.isEmpty()) label(g,status,y+h-22,0xffffb454);
        super.renderContent(g,mx,my,dt);
    }
    private void releaseRemote() { if (texture!=null) { minecraft.getTextureManager().release(TEXTURE); texture=null; } }
    private void releaseLocal() { if (localTexture!=null) { minecraft.getTextureManager().release(LOCAL_TEXTURE); localTexture=null; } }
    private void release() { releaseRemote(); releaseLocal(); }
    @Override public void removed() { release(); super.removed(); }
}
