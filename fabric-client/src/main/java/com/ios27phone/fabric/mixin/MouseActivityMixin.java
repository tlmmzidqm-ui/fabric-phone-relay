package com.ios27phone.fabric.mixin;

import com.ios27phone.fabric.ActivityService;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseActivityMixin {
    @Inject(method="onButton",at=@At("HEAD"))
    private void phone$button(long window,MouseButtonInfo button,int action,CallbackInfo ci) {
        if (action==1) ActivityService.input();
    }
    @Inject(method="onMove",at=@At("HEAD"))
    private void phone$move(CallbackInfo ci) { ActivityService.input(); }
}
