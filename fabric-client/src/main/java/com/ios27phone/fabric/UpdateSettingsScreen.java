package com.ios27phone.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

final class UpdateSettingsScreen extends DeviceScreen {
    private EditBox repo;
    private String status="";
    UpdateSettingsScreen(Screen previous) { super("Updates",previous); }
    @Override protected void init() {
        clearWidgets(); layout();
        button("‹ Back",left(),y+14,60,18,this::onClose);
        repo=field("owner/repository",PhoneUpdater.repository(),left(),y+53,wide(),140);
        button("Save repository",left(),y+78,wide(),20,()->{
            String value=repo.getValue().trim();
            if (!value.isEmpty() && !PhoneUpdater.validRepo(value)) { status="Use owner/repository"; return; }
            ActivityService.data.updateRepository=value; status=ActivityService.save()?"Saved":"Could not save";
        });
        button("Auto updates: "+(ActivityService.data.autoUpdate?"On":"Off"),left(),y+105,wide(),20,()->{
            String draft=repo.getValue(); ActivityService.data.autoUpdate=!ActivityService.data.autoUpdate;
            ActivityService.save(); init(); repo.setValue(draft);
        });
        button("Check for updates",left(),y+132,wide(),20,PhoneUpdater::check);
        button("Graphene / Fabric API: "+(ActivityService.data.autoOptionalMods?"Auto":"Off"),left(),y+157,wide(),20,()->{
            String draft=repo.getValue(); ActivityService.data.autoOptionalMods=!ActivityService.data.autoOptionalMods;
            ActivityService.save(); init(); repo.setValue(draft);
        });
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        PhoneStyle.panel(g,x,y,w,h); label(g,"GitHub release repository",y+38,0xffffffff);
        label(g,status.isEmpty()?PhoneUpdater.status:status,y+188,0xffb7bdc9);
        label(g,"Updates install after closing Minecraft.",y+203,0xffb7bdc9);
        if (!OptionalMods.status.isEmpty()) label(g,OptionalMods.status,y+218,0xffb7bdc9);
        super.extractRenderState(g,mx,my,dt);
    }
}
