package com.ios27phone.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

final class LauncherScreen extends DeviceScreen {
    private record AppEntry(String label, int color, int iconIndex, Runnable launch) {}

    private boolean locked=true;
    private boolean swipingUnlock;
    private double unlockStartY, unlockCurrentY;
    private static final int COLS=4, ROWS=4;
    private final List<AppEntry> entries=new ArrayList<>();
    private final List<int[]> iconRects=new ArrayList<>();

    LauncherScreen(Screen previous) { super("Phone home",previous); }

    private void rebuildEntries() {
        entries.clear();
        entries.add(new AppEntry("Phone",0xff35b967,0,()->launch(0,()->PhoneScreen.create(this,"PHONE"))));
        entries.add(new AppEntry("Messages",0xff3cbb70,1,()->launch(1,()->PhoneScreen.create(this,"MESSAGES"))));
        entries.add(new AppEntry("Contacts",0xff7587a3,2,()->launch(2,()->PhoneScreen.create(this,"CONTACTS"))));
        entries.add(new AppEntry("History",0xffe79836,3,()->launch(3,()->new HistoryScreen(this))));
        entries.add(new AppEntry("YouTube",0xffe63c43,4,()->launch(4,()->new YouTubeScreen(this))));
        entries.add(new AppEntry("Settings",0xff687889,5,()->launch(5,()->PhoneScreen.create(this,"SETTINGS"))));
        entries.add(new AppEntry("FaceTime",0xff35b967,6,()->launch(6,()->new FaceTimeScreen(this))));
        entries.add(new AppEntry("World",0xff4982c8,7,()->launch(7,()->new WorldScreen(this))));
        entries.add(new AppEntry("App Store",0xff1e88e5,8,()->launch(8,()->new AppStoreScreen(this))));
        if (AppStoreState.isInstalled(AppStoreState.SUBWAY))
            entries.add(new AppEntry("Subway",0xfff59e0b,9,()->launch(entriesIndex(9),()->new SubwaySurfersScreen(this))));
        if (AppStoreState.isInstalled(AppStoreState.RPS))
            entries.add(new AppEntry("RPS",0xff8b5cf6,10,()->launch(entriesIndex(10),()->new RpsScreen(this))));
        if (AppStoreState.isInstalled(AppStoreState.XO))
            entries.add(new AppEntry("X/O",0xffec4899,11,()->launch(entriesIndex(11),()->new XoScreen(this))));
    }

    private int entriesIndex(int iconIndex) {
        for (int i=0;i<entries.size();i++) if (entries.get(i).iconIndex()==iconIndex) return i;
        return 0;
    }

    private void launch(int slot, java.util.function.Supplier<DeviceScreen> factory) {
        if (slot<0 || slot>=iconRects.size() || slot>=entries.size()) return;
        int[] r=iconRects.get(slot);
        AppEntry e=entries.get(slot);
        AppTransition.startOpen(r[0],r[1],r[2],r[2],e.color(),e.iconIndex());
        DeviceScreen target=factory.get();
        target.setLaunchOrigin(r[0],r[1],r[2],r[2],e.color(),e.iconIndex());
        minecraft.gui.setScreen(target);
    }

    @Override protected void init() {
        clearWidgets(); layout();
        button("×",x+w-30,y+12,18,16,this::onClose);
        if (locked) {
            // Swipe up anywhere in the lower area to unlock; subtle bar drawn in renderLock.
        } else {
            rebuildEntries();
            iconRects.clear();
            int gap=4;
            int cellW=(wide()-gap*(COLS-1))/COLS;
            int cellH=Math.min(54,Math.max(34,(h-78)/ROWS));
            int topY=y+36;
            for (int i=0;i<entries.size();i++) {
                AppEntry e=entries.get(i);
                int col=i%COLS, row=i/COLS;
                int bx=left()+col*(cellW+gap), by=topY+row*cellH;
                int sz=Math.min(34,Math.min(cellW-4,Math.max(18,cellH-13)));
                iconRects.add(new int[]{bx+(cellW-sz)/2,by+1,sz});
                addRenderableWidget(new AppIconButton(e.label(),e.color(),e.iconIndex(),bx,by,cellW,cellH-2,e.launch()));
            }
            button("Lock",left(),y+h-26,wide(),17,()->{locked=true;swipingUnlock=false;init();});
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (locked && e.x()>=x+8 && e.x()<=x+w-8 && e.y()>=y+h-60 && e.y()<=y+h) {
            swipingUnlock=true;
            unlockStartY=e.y();
            unlockCurrentY=e.y();
            return true;
        }
        return super.mouseClicked(e,doubleClick);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (locked && swipingUnlock) {
            unlockCurrentY=e.y();
            return true;
        }
        return super.mouseDragged(e,dx,dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if (locked && swipingUnlock) {
            double lifted=unlockStartY-e.y();
            swipingUnlock=false;
            if (lifted>=24) {
                locked=false;
                init();
            }
            return true;
        }
        return super.mouseReleased(e);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        if (AppTransition.isClosing() && !locked) {
            float t=AppTransition.progress();
            // Keep the outer phone bezel completely fixed; only the closing app card shrinks into its icon.
            renderHome(g,mx,my,dt);
            g.enableScissor(x+2,y+2,x+w-2,y+h-2);
            float curX=AppTransition.lerp(AppTransition.fullX(),AppTransition.iconX(),t);
            float curY=AppTransition.lerp(AppTransition.fullY(),AppTransition.iconY(),t);
            float curW=AppTransition.lerp(AppTransition.fullW(),AppTransition.iconW(),t);
            float curH=AppTransition.lerp(AppTransition.fullH(),AppTransition.iconH(),t);
            float radius=AppTransition.lerp(14f,Math.min(AppTransition.iconW(),AppTransition.iconH())*0.24f,t);
            int alpha=(int)(255f*(1f-Math.max(0f,(t-0.78f)/0.22f)));
            PhoneStyle.rounded(g,(int)curX,(int)curY,(int)curW,(int)curH,(int)radius,
                    AppTransition.withAlpha(AppTransition.color(),alpha));
            int glyphSize=(int)Math.min(curW,curH)*7/10;
            if (glyphSize>=6 && AppTransition.appIndex()>=0) {
                AppTransition.drawIconGlyph(g,(int)(curX+curW/2f),(int)(curY+curH/2f),
                        glyphSize,AppTransition.appIndex(),AppTransition.color());
            }
            g.disableScissor();
            return;
        }
        renderHome(g,mx,my,dt);
    }

    private void renderHome(GuiGraphicsExtractor g,int mx,int my,float dt) {
        PhoneStyle.panel(g,x,y,w,h);
        if (locked) {
            float pull=swipingUnlock?(float)Math.max(0.0,Math.min(1.0,(unlockStartY-unlockCurrentY)/140.0)):0f;
            int offsetY=(int)(-pull*(h*0.42f));
            // Reveal the home screen wallpaper underneath while swiping up.
            g.fillGradient(x+3,y+19,x+w-3,y+h-17,0xff2f58a6,0xff5f3b86);
            g.enableScissor(x+2,y+2,x+w-2,y+h-2);
            g.pose().pushMatrix();
            g.pose().translate(0,offsetY);
            // Sky-blue iOS 26/27 Liquid Glass wallpaper gradient matching reference photo.
            g.fillGradient(x+3,y+19,x+w-3,y+h/2+10,0xff4f86c6,0xff8cb9e8);
            g.fillGradient(x+3,y+h/2+10,x+w-3,y+h-17,0xff8cb9e8,0xff62a0dc);
            g.fill(x+w/2-22,y+6,x+w/2+22,y+11,0xff050506);
            String time=LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
            int cx=x+w/2;
            String date=LocalDate.now().format(DateTimeFormatter.ofPattern("EEE d · MMM"));
            g.centeredText(font,date,cx,y+24,0xeef4f9ff);

            // Tall vertically-stretched ultra-condensed Liquid Glass clock numerals.
            int textW=Math.max(1,font.width(time));
            float targetW=(w-28);
            float scaleX=Math.max(2.0f,Math.min(5.2f,targetW/textW));
            float targetH=Math.max(70,h*0.40f);
            float scaleY=Math.max(scaleX*2.1f,Math.min(18.0f,targetH/9.0f));
            int clockTop=y+39;

            g.pose().pushMatrix();
            g.pose().translate(cx,clockTop+1.5f);
            g.pose().scale(scaleX,scaleY);
            g.centeredText(font,time,0,0,0x331c3554);
            g.pose().popMatrix();

            g.pose().pushMatrix();
            g.pose().translate(cx,clockTop);
            g.pose().scale(scaleX,scaleY);
            g.centeredText(font,time,0,0,0xedf8fbff);
            g.pose().popMatrix();

            int unread=ActivityService.unread(), missed=ActivityService.missedCount();
            if (unread>0 || missed>0) {
                int yy=y+h-76;
                PhoneStyle.rounded(g,x+14,yy,w-28,24,10,0x661a2638);
                g.centeredText(font,unread+" unread · "+missed+" missed",cx,yy+8,0xffffffff);
            }
            g.centeredText(font,"Swipe up to unlock",cx,y+h-26,0xddffffff);
            g.pose().popMatrix();
            g.disableScissor();
        } else {
            g.fillGradient(x+3,y+19,x+w-3,y+h-17,0xff2f58a6,0xff5f3b86);
            g.fill(x+w/2-22,y+6,x+w/2+22,y+11,0xff050506);
            String time=LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm"));
            g.text(font,time,left(),y+23,0xffffffff,false);
            PhoneStyle.rounded(g,x+8,y+h-29,w-16,22,10,0x44ffffff);
        }
        super.renderContent(g,mx,my,dt);
    }
}
