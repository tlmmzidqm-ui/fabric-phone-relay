package com.ios27phone.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

final class DisplaySettingsScreen extends DeviceScreen {
    DisplaySettingsScreen(Screen previous) { super("Display",previous); }
    @Override protected void init() {
        clearWidgets(); layout();
        button("‹ Back",left(),y+14,60,18,this::onClose);
        button("Idle island: "+(ActivityService.data.showIdleIsland?"On":"Off"),left(),y+57,wide(),22,()->{
            ActivityService.data.showIdleIsland=!ActivityService.data.showIdleIsland;
            ActivityService.save(); init();
        });
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        PhoneStyle.panel(g,x,y,w,h); label(g,"Display",y+38,0xffffffff);
        label(g,"Alerts still appear.",y+88,0xffb7bdc9); super.extractRenderState(g,mx,my,dt);
    }
}
