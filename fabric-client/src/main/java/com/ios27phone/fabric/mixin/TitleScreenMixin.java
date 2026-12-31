package com.ios27phone.fabric.mixin;

import com.ios27phone.fabric.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    protected TitleScreenMixin(Component title) { super(title); }
    @Inject(method = "init", at = @At("TAIL"))
    private void phone$button(CallbackInfo ci) {
        addRenderableWidget(Button.builder(Component.literal("Phone"), b -> {
            Minecraft client = Minecraft.getInstance();
            if (Ios27PhoneMod.IDENTITY == null || !Ios27PhoneMod.IDENTITY.setupComplete) SetupScreen.open(client);
            else PhoneScreen.open(client);
        }).bounds(Math.max(4, width - 88), 8, 80, 20).build());
    }
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void phone$island(GuiGraphicsExtractor g, int x, int y, float delta, CallbackInfo ci) {
        IslandRenderer.render(g);
    }
}
