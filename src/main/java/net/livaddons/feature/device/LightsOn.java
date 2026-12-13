/*
 * Ported from Skyblocker (https://github.com/SkyblockerMod/Skyblocker),
 * licensed under the GNU Lesser General Public License v3.0. This file is distributed under the same license.
 */
package net.livaddons.feature.device;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

import java.util.List;

public final class LightsOn {
    private static final BlockPos TOP_LEFT = new BlockPos(62, 136, 142);
    private static final BlockPos TOP_RIGHT = new BlockPos(58, 136, 142);
    private static final BlockPos MIDDLE_TOP = new BlockPos(60, 135, 142);
    private static final BlockPos MIDDLE_BOTTOM = new BlockPos(60, 134, 142);
    private static final BlockPos BOTTOM_LEFT = new BlockPos(62, 133, 142);
    private static final BlockPos BOTTOM_RIGHT = new BlockPos(58, 133, 142);
    private static final BlockPos[] LEVERS = {TOP_LEFT, TOP_RIGHT, MIDDLE_TOP, MIDDLE_BOTTOM, BOTTOM_LEFT, BOTTOM_RIGHT};
    private static final int RED = DyeColor.RED.getTextureDiffuseColor() & 0xFFFFFF;
    /** Higher than typical to ensure it stands out from redstone lamps that are off. */
    private static final float ALPHA = 0.75f;

    private LightsOn() {
    }

    static void extractRendering(List<Devices.Box> boxes) {
        if (!shouldProcess()) return;

        for (BlockPos lever : LEVERS) {
            ClientLevel world = Minecraft.getInstance().level;
            BlockState state = world.getBlockState(lever);

            if (state.getBlock().equals(Blocks.LEVER) && state.hasProperty(BlockStateProperties.POWERED) && !state.getValue(BlockStateProperties.POWERED)) {
                AABB box = Devices.getBlockBoundingBox(world, state, lever);

                if (box != null) {
                    boxes.add(new Devices.Box(box, RED, ALPHA, true, false, 0f, false));
                }
            }
        }
    }

    private static boolean shouldProcess() {
        return Devices.solveLightsOn && Devices.inBoss() && Minecraft.getInstance().level != null;
    }
}
