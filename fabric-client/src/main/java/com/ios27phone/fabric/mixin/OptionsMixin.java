package com.ios27phone.fabric.mixin;

import com.ios27phone.fabric.PhoneKeys;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.Arrays;

@Mixin(Options.class)
public abstract class OptionsMixin {
    @Shadow @Final @Mutable public KeyMapping[] keyMappings;
    @Inject(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;load()V", shift = At.Shift.BEFORE))
    private void phone$keys(CallbackInfo ci) {
        int size = keyMappings.length;
        keyMappings = Arrays.copyOf(keyMappings, size + 2);
        keyMappings[size] = PhoneKeys.OPEN;
        keyMappings[size+1] = PhoneKeys.CALL;
    }
}
