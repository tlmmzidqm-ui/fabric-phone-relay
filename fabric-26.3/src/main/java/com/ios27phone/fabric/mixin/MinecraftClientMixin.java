package com.ios27phone.fabric.mixin;

import com.ios27phone.fabric.Ios27PhoneMod;
import com.ios27phone.fabric.KeybindController;
import com.ios27phone.fabric.PhoneScreen;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void ios27phone$onTick(CallbackInfo ci) {
        KeybindController.poll((Minecraft) (Object) this);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void ios27phone$onClose(CallbackInfo ci) {
        if (Ios27PhoneMod.RELAY != null) {
            Ios27PhoneMod.RELAY.stop();
        }
    }

    public void ios27phone$openPhone() {
        PhoneScreen.open((Minecraft) (Object) this);
    }
}
