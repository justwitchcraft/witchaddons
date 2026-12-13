package net.livaddons.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.livaddons.feature.TimeChanger;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(AtmosphericFogEnvironment.class)
public class AtmosphericFogTimeMixin {
    @WrapMethod(method = "getBaseColor")
    private int witchaddons$timeChanger(ClientLevel level, Camera camera, int renderDistance, float partialTicks,
                                        Operation<Integer> original) {
        TimeChanger.extractingSky = TimeChanger.enabled;
        try {
            return original.call(level, camera, renderDistance, partialTicks);
        } finally {
            TimeChanger.extractingSky = false;
        }
    }
}
