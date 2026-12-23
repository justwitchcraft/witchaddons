package net.livaddons.mixin;

import net.livaddons.feature.Tweaks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class HudItemNameMixin {
    @Inject(method = "extractSelectedItemName", at = @At("HEAD"), cancellable = true)
    private void witchaddons$hideHotbarTooltip(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (Tweaks.shouldHideHotbarTooltips()) ci.cancel();
    }
}
