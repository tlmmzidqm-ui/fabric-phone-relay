package com.ios27phone.fabric.mixin;

import com.ios27phone.fabric.ActivityService;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardActivityMixin {
    @Inject(method="keyPress",at=@At("HEAD"))
    private void phone$input(long window,int action,KeyEvent event,CallbackInfo ci) {
        if (action==1) ActivityService.input();
    }
}
