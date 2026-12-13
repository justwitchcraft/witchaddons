package net.livaddons.mixin;

import net.livaddons.feature.Particles;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParticleEngine.class)
public class ParticleEngineMixin {
    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
    private void witchaddons$hideParticle(ParticleOptions options, double x, double y, double z,
                                          double xd, double yd, double zd, CallbackInfoReturnable<Particle> cir) {
        if (Particles.isHidden(options.getType())) cir.setReturnValue(null);
    }

    @Inject(method = "addDestroyBlockEffect", at = @At("HEAD"), cancellable = true)
    private void witchaddons$hideBlockBreak(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (Particles.isHidden(Particles.BLOCK_BREAK)) ci.cancel();
    }

    @Inject(method = "addBreakingBlockEffect", at = @At("HEAD"), cancellable = true)
    private void witchaddons$hideBlockCrack(BlockPos pos, Direction direction, CallbackInfo ci) {
        if (Particles.isHidden(Particles.BLOCK_CRACK)) ci.cancel();
    }
}
