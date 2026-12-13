package net.livaddons.mixin;

import net.livaddons.feature.Particles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public class ClientLevelParticlesMixin {
    @Inject(method = "addDestroyBlockEffect", at = @At("HEAD"), cancellable = true)
    private void witchaddons$hideBlockBreak(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (Particles.isHidden(Particles.BLOCK_BREAK)) ci.cancel();
    }

    @Inject(method = "addBreakingBlockEffect", at = @At("HEAD"), cancellable = true)
    private void witchaddons$hideBlockCrack(BlockPos pos, Direction direction, CallbackInfo ci) {
        if (Particles.isHidden(Particles.BLOCK_CRACK)) ci.cancel();
    }
}
