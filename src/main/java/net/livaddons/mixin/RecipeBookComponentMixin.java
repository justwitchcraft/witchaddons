package net.livaddons.mixin;

import net.livaddons.feature.Tweaks;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RecipeBookComponent.class)
public abstract class RecipeBookComponentMixin {
    @Shadow
    protected abstract void setVisible(boolean visible);

    @Inject(method = "init", at = @At("TAIL"))
    private void witchaddons$closeRecipeBook(CallbackInfo ci) {
        if (Tweaks.shouldCloseRecipeBook()) setVisible(false);
    }
}
