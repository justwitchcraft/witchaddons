/*
 * Ported from Skyblocker (https://github.com/SkyblockerMod/Skyblocker),
 * licensed under the GNU Lesser General Public License v3.0. This file is distributed under the same license.
 */
package net.livaddons.mixin;

import net.livaddons.feature.device.Devices;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class ClientLevelBlockUpdateMixin implements BlockGetter {
    @Unique
    private BlockState witchaddons$oldState;

    @Inject(method = "setServerVerifiedBlockState", at = @At("HEAD"))
    private void witchaddons$clearOldState(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
        witchaddons$oldState = null;
    }

    @Inject(method = "setServerVerifiedBlockState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z"))
    private void witchaddons$beforeBlockUpdate(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
        witchaddons$oldState = getBlockState(pos);
    }

    /** The pos can be mutable when this is called by chunk delta updates, so copy it before storing it. */
    @Inject(method = "setServerVerifiedBlockState", at = @At("RETURN"))
    private void witchaddons$afterBlockUpdate(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
        BlockState old = witchaddons$oldState;
        witchaddons$oldState = null;
        Devices.onBlockStateUpdate(pos, old, state);
    }
}
