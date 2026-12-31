package com.ios27phone.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.InputConstants;

import java.nio.file.Path;

final class YouTubeScreen extends DeviceScreen {
    private static final Identifier TEXTURE=Identifier.fromNamespaceAndPath("ios27phone","youtube_frame");
    private PhoneBrowser browser;
    private DynamicTexture texture;
    private boolean expanded, focused, pressed;
    private int vx,vy,vw,vh, imageW, imageH;
    private double mouseX,mouseY;

    YouTubeScreen(Screen previous) { super("YouTube",previous); }
    @Override protected void init() {
        clearWidgets(); layout();
        if (expanded) { x=Math.max(5,width/10); y=Math.max(5,height/20); w=width-2*x; h=height-2*y; }
        button("‹ Back",left(),y+14,50,18,this::onClose);
        button(expanded?"Phone":"Expand",x+w-66,y+14,54,18,()->{expanded=!expanded;init();});
        int availableW=Math.max(1,w-16), availableH=Math.max(1,h-72);
        vw=Math.min(availableW,availableH*PhoneBrowser.WIDTH/PhoneBrowser.HEIGHT);
        vh=Math.max(1,vw*PhoneBrowser.HEIGHT/PhoneBrowser.WIDTH);
        vx=x+(w-vw)/2; vy=y+38+(availableH-vh)/2;
        if (browser==null) {
            Path path=PhoneBrowser.findBrowser();
            if (path!=null) browser=new PhoneBrowser(path);
        }
        if (browser!=null) {
            button("Feed",left(),y+h-29,52,18,()->{focused=false;browser.navigate("https://www.youtube.com/shorts");});
            button("Retry",x+w-64,y+h-29,52,18,()->{stopBrowser();init();});
        } else if (BrowserInstaller.supported()) {
            button(BrowserInstaller.running?"Installing…":"Download browser",left(),y+105,wide(),22,()->{
                if (!BrowserInstaller.running) BrowserInstaller.install();
            });
            button("Check again",left(),y+132,wide(),22,this::init);
        }
    }
    @Override public void tick() {
        if (browser==null) {
            if (!BrowserInstaller.running && !BrowserInstaller.status.isEmpty() && PhoneBrowser.findBrowser()!=null) init();
            return;
        }
        byte[] frame=browser.frame.getAndSet(null);
        if (frame==null) return;
        try (NativeImage image=NativeImage.read(frame)) {
            int iw=image.getWidth(), ih=image.getHeight();
            if (iw<1 || ih<1 || iw>1024 || ih>2048) return;
            if (texture==null || iw!=imageW || ih!=imageH) {
                releaseTexture(); imageW=iw; imageH=ih;
                texture=new DynamicTexture("ios27phone youtube",iw,ih,false);
                minecraft.getTextureManager().register(TEXTURE,texture);
            }
            texture.getPixels().copyFrom(image); texture.upload();
        } catch (Exception e) { org.slf4j.LoggerFactory.getLogger("ios27phone").debug("Invalid browser frame",e); }
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        PhoneStyle.panel(g,x,y,w,h);
        if (browser==null) {
            label(g,"YouTube",y+46,0xffffffff);
            label(g,"Chrome or Edge is required.",y+62,0xffb7bdc9);
            label(g,"Download Chrome if needed.",y+76,0xffb7bdc9);
            if (!BrowserInstaller.status.isEmpty()) label(g,BrowserInstaller.status,y+160,0xffffb454);
        } else if (texture!=null) {
            g.blit(RenderPipelines.GUI_TEXTURED,TEXTURE,vx,vy,0f,0f,vw,vh,imageW,imageH,imageW,imageH);
        } else {
            g.centeredText(font,PhoneStyle.fit(font,browser.status,w-20),x+w/2,y+h/2,0xffb7bdc9);
        }
        super.extractRenderState(g,mx,my,dt);
    }
    private boolean inside(double mx,double my) { return mx>=vx && my>=vy && mx<vx+vw && my<vy+vh; }
    private void pointer(String type,double mx,double my,int button,double delta) {
        if (browser==null) return;
        double px=Math.max(0,Math.min(PhoneBrowser.WIDTH-1,(mx-vx)*PhoneBrowser.WIDTH/vw));
        double py=Math.max(0,Math.min(PhoneBrowser.HEIGHT-1,(my-vy)*PhoneBrowser.HEIGHT/vh));
        browser.mouse(type,px,py,button,delta);
    }
    @Override public void mouseMoved(double mx,double my) {
        super.mouseMoved(mx,my); mouseX=mx; mouseY=my;
        if (inside(mx,my)) pointer("mouseMoved",mx,my,0,0);
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick) {
        if (browser!=null && inside(e.x(),e.y())) {
            focused=true; pressed=true; pointer("mousePressed",e.x(),e.y(),e.button(),0); return true;
        }
        focused=false; return super.mouseClicked(e,doubleClick);
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if (pressed && browser!=null) { pressed=false; pointer("mouseReleased",e.x(),e.y(),e.button(),0); return true; }
        return super.mouseReleased(e);
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy) {
        if (pressed && browser!=null) { pointer("mouseMoved",e.x(),e.y(),e.button(),0); return true; }
        return super.mouseDragged(e,dx,dy);
    }
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical) {
        if (browser!=null && inside(mx,my)) { pointer("mouseWheel",mx,my,0,-vertical*110); return true; }
        return super.mouseScrolled(mx,my,horizontal,vertical);
    }
    private int modifiers(int m) { return ((m&4)!=0?1:0)|((m&2)!=0?2:0)|((m&8)!=0?4:0)|((m&1)!=0?8:0); }
    private int virtualKey(int key) {
        if (key>=32 && key<=90) return key;
        return switch(key) {
            case InputConstants.KEY_RETURN,InputConstants.KEY_NUMPADENTER -> 13;
            case InputConstants.KEY_BACKSPACE -> 8; case InputConstants.KEY_TAB -> 9; case InputConstants.KEY_DELETE -> 46;
            case InputConstants.KEY_LEFT -> 37; case InputConstants.KEY_UP -> 38; case InputConstants.KEY_RIGHT -> 39; case InputConstants.KEY_DOWN -> 40;
            case InputConstants.KEY_HOME -> 36; case InputConstants.KEY_END -> 35; case InputConstants.KEY_PAGEUP -> 33; case InputConstants.KEY_PAGEDOWN -> 34;
            default -> 0;
        };
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if (e.key()==InputConstants.KEY_ESCAPE) { onClose(); return true; }
        if (!focused || browser==null) return super.keyPressed(e);
        if ((e.modifiers()&2)!=0 && e.key()==InputConstants.KEY_V) {
            browser.text(minecraft.keyboardHandler.getClipboard()); return true;
        }
        int key=virtualKey(e.key()); if (key!=0) browser.key("rawKeyDown",key,modifiers(e.modifiers()));
        return true;
    }
    @Override public boolean keyReleased(KeyEvent e) {
        if (focused && browser!=null) { int key=virtualKey(e.key()); if (key!=0) browser.key("keyUp",key,modifiers(e.modifiers())); return true; }
        return super.keyReleased(e);
    }
    @Override public boolean charTyped(CharacterEvent e) {
        if (focused && browser!=null) { browser.text(e.codepointAsString()); return true; }
        return super.charTyped(e);
    }
    private void releaseTexture() {
        if (texture!=null) { minecraft.getTextureManager().release(TEXTURE); texture=null; }
    }
    private void stopBrowser() { if (browser!=null) { browser.close(); browser=null; } releaseTexture(); focused=false; pressed=false; }
    @Override public void removed() { stopBrowser(); super.removed(); }
}
