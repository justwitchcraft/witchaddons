package net.livaddons.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.livaddons.feature.TimeChanger;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SkyRenderer.class)
public class SkyRendererTimeMixin {
    @WrapMethod(method = "extractRenderState")
    private void witchaddons$timeChanger(ClientLevel level, float partialTicks, Camera camera, SkyRenderState state,
                                         Operation<Void> original) {
        TimeChanger.extractingSky = TimeChanger.enabled;
        try {
            original.call(level, partialTicks, camera, state);
        } finally {
            TimeChanger.extractingSky = false;
        }
    }
}
