package net.livaddons.mixin;

import net.livaddons.feature.dungeon.DungeonScore;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityEventMixin {
    @Inject(method = "handleEntityEvent", at = @At("HEAD"))
    private void livaddons$onEntityEvent(byte id, CallbackInfo ci) {
        DungeonScore.onEntityEvent((LivingEntity) (Object) this, id);
    }
}
