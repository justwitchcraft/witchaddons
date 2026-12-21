package net.livaddons.mixin;

import net.livaddons.feature.BloodCamp;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

@Mixin(Entity.class)
public abstract class EntityMoveMixin {
    /** Every server move/position-sync packet ends up here with the new server position. */
    @Inject(method = "moveOrInterpolateTo(Ljava/util/Optional;Ljava/util/Optional;Ljava/util/Optional;)V", at = @At("HEAD"))
    private void livaddons$onServerMove(Optional<Vec3> pos, Optional<Float> yRot, Optional<Float> xRot, CallbackInfo ci) {
        pos.ifPresent(p -> BloodCamp.onEntityMove((Entity) (Object) this, p));
    }
}
