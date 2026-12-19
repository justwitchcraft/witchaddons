package net.livaddons.mixin;

import net.livaddons.feature.HideLightnings;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lightning also makes the whole sky flash, so skip that together with the bolt. */
@Mixin(ClientLevel.class)
public abstract class ClientLevelLightningFlashMixin {
    @Inject(method = "setSkyFlashTime", at = @At("HEAD"), cancellable = true)
    private void witchaddons$hideLightningFlash(int time, CallbackInfo ci) {
        if (HideLightnings.active()) ci.cancel();
    }
}
