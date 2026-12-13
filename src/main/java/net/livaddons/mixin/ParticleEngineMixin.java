package net.livaddons.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import net.livaddons.feature.Particles;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ParticleEngine.class)
public class ParticleEngineMixin {
    /**
     * Hidden particles are still created and returned (callers such as fireworks expect a non-null particle),
     * but they are never added to the engine, so they never tick or render.
     */
    @WrapWithCondition(method = "createParticle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/particle/ParticleEngine;add(Lnet/minecraft/client/particle/Particle;)V"))
    private boolean witchaddons$hideParticle(ParticleEngine engine, Particle particle,
                                             @Local(argsOnly = true) ParticleOptions options) {
        return !Particles.isHidden(options.getType());
    }
}
