package net.livaddons.mixin;

import net.livaddons.feature.HideLightnings;
import net.livaddons.feature.LeapMenu;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderHideMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void witchaddons$hideAfterLeap(E entity, Frustum frustum, double camX, double camY,
                                                              double camZ, CallbackInfoReturnable<Boolean> cir) {
        if (LeapMenu.shouldHide(entity) || HideLightnings.shouldHide(entity)) cir.setReturnValue(false);
    }
}
