package net.livaddons.mixin;

import net.livaddons.feature.Fullbright;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Lightmap.class)
public class LightmapMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void livaddons$fullbright(LightmapRenderState state, CallbackInfo ci) {
        Fullbright.apply(state);
    }
}
