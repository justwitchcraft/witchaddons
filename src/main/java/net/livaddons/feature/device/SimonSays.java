/*
 * Ported from Skyblocker (https://github.com/SkyblockerMod/Skyblocker),
 * licensed under the GNU Lesser General Public License v3.0. This file is distributed under the same license.
 */
package net.livaddons.feature.device;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class SimonSays {
    private static final AABB BOARD_AREA = AABB.encapsulatingFullBlocks(new BlockPos(111, 123, 92), new BlockPos(111, 120, 95));
    private static final AABB BUTTONS_AREA = AABB.encapsulatingFullBlocks(new BlockPos(110, 123, 92), new BlockPos(110, 120, 95));
    private static final BlockPos START_BUTTON = new BlockPos(110, 121, 91);
    private static final int GREEN = DyeColor.LIME.getTextureDiffuseColor() & 0xFFFFFF;
    private static final int YELLOW = DyeColor.YELLOW.getTextureDiffuseColor() & 0xFFFFFF;
    private static final Set<BlockPos> CLICKED_BUTTONS = new HashSet<>();
    // This MUST be an array list since this is meant to track the order in which the buttons must be clicked by the player.
    private static final List<BlockPos> SIMON_PATTERN = new ArrayList<>();

    private SimonSays() {
    }

    static void init() {
        UseBlockCallback.EVENT.register(SimonSays::onBlockInteract);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> reset());
    }

    //When another player is pressing the buttons hypixel doesnt send block or block state updates
    //so you can't see it which means the solver can only count the buttons you press yourself
    private static InteractionResult onBlockInteract(Player player, Level world, InteractionHand hand, BlockHitResult hitResult) {
        if (world.isClientSide() && shouldProcess()) {
            BlockPos pos = hitResult.getBlockPos();
            Block block = world.getBlockState(pos).getBlock();

            if (block.equals(Blocks.STONE_BUTTON)) {
                if (BUTTONS_AREA.contains(Vec3.atLowerCornerOf(pos))) {
                    CLICKED_BUTTONS.add(pos.immutable());
                } else if (pos.equals(START_BUTTON)) {
                    reset();
                }
            }
        }
        return InteractionResult.PASS;
    }

    //If the player goes out of the range required to receive block/chunk updates then their solver won't detect stuff
    static void onBlockUpdate(BlockPos pos, BlockState oldState, BlockState newState) {
        if (shouldProcess()) {
            Vec3 posVec = Vec3.atLowerCornerOf(pos);
            Block newBlock = newState.getBlock();

            if (BOARD_AREA.contains(posVec) && newBlock.equals(Blocks.OBSIDIAN) && oldState != null && oldState.getBlock().equals(Blocks.SEA_LANTERN)) {
                SIMON_PATTERN.add(pos.immutable()); //Convert to immutable because chunk delta updates use the mutable variant
            } else if (BUTTONS_AREA.contains(posVec) && newBlock.equals(Blocks.AIR)) {
                //Upon reaching the showing of the next sequence we need to reset the state so that we don't show old data
                reset();
            }
        }
    }

    static void extractRendering(List<Devices.Box> boxes) {
        if (shouldProcess()) {
            int buttonsRendered = 0;

            for (BlockPos pos : SIMON_PATTERN) {
                //Offset to west (x - 1) to get the position of the button from the sea lantern block
                BlockPos buttonPos = pos.west();
                ClientLevel world = Objects.requireNonNull(Minecraft.getInstance().level);
                BlockState state = world.getBlockState(buttonPos);

                //If the button hasn't been clicked yet
                //Also don't do anything if the button isn't there which means the device is showing the sequence
                if (!CLICKED_BUTTONS.contains(buttonPos) && state.getBlock().equals(Blocks.STONE_BUTTON)) {
                    AABB outline = Devices.getBlockBoundingBox(world, state, buttonPos);

                    if (outline != null) {
                        int colour = buttonsRendered == 0 ? GREEN : YELLOW;

                        boxes.add(new Devices.Box(outline, colour, 0.5f, true, false, 0f, true));
                        boxes.add(new Devices.Box(outline, colour, 1f, false, true, 5f, true));

                        if (++buttonsRendered == 2) return;
                    }
                }
            }
        }
    }

    private static boolean shouldProcess() {
        return Devices.solveSimonSays && Devices.inBoss() && Minecraft.getInstance().level != null;
    }

    private static void reset() {
        CLICKED_BUTTONS.clear();
        SIMON_PATTERN.clear();
    }
}
