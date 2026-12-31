package com.ios27phone.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

abstract class DeviceScreen extends Screen {
    protected int x,y,w,h;
    protected final Screen previous;
    private boolean swipingHome;
    private double swipeStartY, swipeCurrentY;
    private int homeIconX, homeIconY, homeIconW, homeIconH, homeIconColor = 0xff22252e, homeAppIndex = -1;

    protected DeviceScreen(String title, Screen previous) {
        super(Component.literal(title));
        this.previous = previous;
    }

    void setLaunchOrigin(int ix, int iy, int iw, int ih, int color, int index) {
        this.homeIconX = ix; this.homeIconY = iy; this.homeIconW = iw; this.homeIconH = ih;
        this.homeIconColor = color; this.homeAppIndex = index;
    }

    protected void layout() {
        w=Math.min(220,width-10); h=Math.min(380,height-8);
        x=(width-w)/2; y=(height-h)/2;
    }
    protected int left() { return x+12; }
    protected int wide() { return w-24; }
    protected void button(String text,int bx,int by,int bw,int bh,Runnable action) {
        addRenderableWidget(new PhoneButton(text,bx,by,bw,bh,action));
    }
    protected EditBox field(String hint,String value,int bx,int by,int bw,int max) {
        EditBox box=new EditBox(font,bx,by,bw,20,Component.literal(hint));
        box.setMaxLength(max); box.setHint(Component.literal(hint)); box.setValue(value);
        addRenderableWidget(box); return box;
    }
    protected void label(GuiGraphicsExtractor g,String text,int yy,int color) {
        PhoneStyle.label(g,font,PhoneStyle.fit(font,text,wide()),left(),yy,color);
    }

    protected boolean hasHomeBar() {
        return !(this instanceof LauncherScreen) && previous instanceof LauncherScreen;
    }

    protected boolean checkHomeBarClick(MouseButtonEvent e) {
        if (!hasHomeBar()) return false;
        int barLeft = x + w / 2 - 48, barRight = x + w / 2 + 48;
        if (e.x() >= barLeft && e.x() <= barRight && e.y() >= y + h - 18 && e.y() <= y + h) {
            swipingHome = true;
            swipeStartY = e.y();
            swipeCurrentY = e.y();
            return true;
        }
        return false;
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (checkHomeBarClick(e)) return true;
        return super.mouseClicked(e, doubleClick);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (swipingHome) {
            swipeCurrentY = e.y();
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if (swipingHome) {
            double lifted = swipeStartY - e.y();
            swipingHome = false;
            // Require an actual hold-and-swipe upward (not just clicking the bar).
            if (lifted >= 24) {
                onClose();
            }
            return true;
        }
        return super.mouseReleased(e);
    }

    protected void renderContent(GuiGraphicsExtractor g, int mx, int my, float dt) {
        super.extractRenderState(g, mx, my, dt);
    }

    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float dt) { g.fill(0,0,width,height,0x88000000); }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        if (AppTransition.isOpening() && !(this instanceof LauncherScreen)) {
            float t = AppTransition.progress();
            // Keep the outer phone bezel completely fixed; animate only the inner app logo/content.
            PhoneStyle.panel(g, x, y, w, h);
            float ix = AppTransition.iconX(), iy = AppTransition.iconY();
            float iw = AppTransition.iconW(), ih = AppTransition.iconH();
            float curX = AppTransition.lerp(ix, x + 2, t);
            float curY = AppTransition.lerp(iy, y + 2, t);
            float curW = AppTransition.lerp(iw, w - 4, t);
            float curH = AppTransition.lerp(ih, h - 4, t);
            float scaleX = curW / Math.max(1f, w);
            float scaleY = curH / Math.max(1f, h);

            g.enableScissor(x + 2, y + 2, x + w - 2, y + h - 2);
            g.pose().pushMatrix();
            g.pose().translate(curX + curW / 2f, curY + curH / 2f);
            g.pose().scale(scaleX, scaleY);
            g.pose().translate(-(x + w / 2f), -(y + h / 2f));
            renderContent(g, mx, my, dt);
            g.pose().popMatrix();

            if (t < 0.70f) {
                int alpha = (int) (255f * (1f - t / 0.70f));
                int radius = (int) AppTransition.lerp(Math.min(iw, ih) * 0.25f, 14f, t);
                PhoneStyle.rounded(g, (int) curX, (int) curY, (int) curW, (int) curH, radius,
                        AppTransition.withAlpha(AppTransition.color(), alpha));
                if (t < 0.45f && AppTransition.appIndex() >= 0) {
                    int glyphSize = (int) AppTransition.lerp(Math.min(iw, ih) * 0.85f, Math.min(w, h) * 0.32f, t);
                    AppTransition.drawIconGlyph(g, (int) (curX + curW / 2f), (int) (curY + curH / 2f),
                            glyphSize, AppTransition.appIndex(), AppTransition.color());
                }
            }
            g.disableScissor();
            return;
        }

        if (swipingHome) {
            float pull = (float) Math.max(0.0, Math.min(1.0, (swipeStartY - swipeCurrentY) / 140.0));
            // Keep the outer phone bezel fixed; only the inner app lifts & shrinks inside the phone.
            PhoneStyle.panel(g, x, y, w, h);
            g.fillGradient(x + 3, y + 19, x + w - 3, y + h - 17, 0xff2f58a6, 0xff5f3b86);
            float scale = 1f - pull * 0.34f;
            float liftY = pull * -42f;
            g.enableScissor(x + 2, y + 2, x + w - 2, y + h - 2);
            g.pose().pushMatrix();
            g.pose().translate(x + w / 2f, y + h / 2f + liftY);
            g.pose().scale(scale, scale);
            g.pose().translate(-(x + w / 2f), -(y + h / 2f));
            renderContent(g, mx, my, dt);
            g.pose().popMatrix();
            g.disableScissor();
            return;
        }

        renderContent(g, mx, my, dt);
    }

    @Override public void onClose() {
        if (hasHomeBar() && homeIconW > 0 && homeIconH > 0) {
            AppTransition.startClose(x + 2, y + 2, w - 4, h - 4, homeIconX, homeIconY, homeIconW, homeIconH, homeIconColor, homeAppIndex);
        }
        minecraft.gui.setScreen(previous);
    }

    @Override public boolean isPauseScreen() { return false; }
}
