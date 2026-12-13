/*
 * Ported from Skyblocker (https://github.com/SkyblockerMod/Skyblocker),
 * licensed under the GNU Lesser General Public License v3.0. This file is distributed under the same license.
 */
package net.livaddons.feature.device;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public final class ArrowAlign {
    private static final BlockPos LEFT_TOP = new BlockPos(-2, 124, 79);
    private static final AABB FRAMES_AREA = AABB.encapsulatingFullBlocks(LEFT_TOP, new BlockPos(-3, 120, 75));
    private static final Logger LOGGER = LoggerFactory.getLogger("WitchAddons Arrow Align Solver");

    private static int[] currentSolution = null;
    private static boolean noSolution = false;

    private ArrowAlign() {
    }

    static void init() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> reset());
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            for (String root : new String[]{"witchaddons", "wa"}) {
                dispatcher.register(literal(root).then(literal("dungeons").then(literal("device").then(literal("arrow-align")
                        .then(literal("solve").executes(context -> {
                            findSolution();
                            return 1;
                        }))))));
            }
        });
    }

    static void extractRendering(List<Devices.Text> texts) {
        Minecraft client = Minecraft.getInstance();
        if (shouldProcess() && client.player.position().distanceToSqr(FRAMES_AREA.getCenter()) < 64) {
            if (currentSolution == null && !noSolution) {
                findSolution();
            }
            if (!noSolution) {
                List<ItemFrame> frameEntitiesList = getFrameEntitiesList();
                for (ItemFrame frameEntity : frameEntitiesList) {
                    int now = frameEntity.getRotation();
                    int expect = currentSolution[getSolutionIndex(frameEntity.blockPosition())];
                    if (expect >= 0) {
                        int remaining = (expect + 8 - now) % 8;
                        if (remaining > 0) {
                            int color = Devices.interpolate(0xFF00FF00, 0xFFFF0000, remaining / 7d);
                            texts.add(new Devices.Text(frameEntity.position().add(0.3, 0, 0), String.valueOf(remaining), 0xFF000000 | color));
                        }
                    }
                }
            }
        }
    }

    private static List<ItemFrame> getFrameEntitiesList() {
        return Minecraft.getInstance().level.getEntitiesOfClass(ItemFrame.class, FRAMES_AREA, frame -> true);
    }

    private static int getSolutionIndex(BlockPos pos) {
        return (LEFT_TOP.getY() - pos.getY()) * 5 + LEFT_TOP.getZ() - pos.getZ();
    }

    private static void findSolution() {
        if (Minecraft.getInstance().level == null) return;
        List<ItemFrame> frameEntitiesList = getFrameEntitiesList();

        Optional<int[]> solution = Align.SOLUTIONS.stream()
                .filter(rotations -> {
                    for (ItemFrame itemFrame : frameEntitiesList) {
                        switch (rotations[getSolutionIndex(itemFrame.blockPosition())]) {
                            case Align.X -> {
                                return false;
                            }
                            case Align.S -> {
                                if (!itemFrame.getItem().is(Items.WOOL.lime())) return false;
                            }
                            case Align.E -> {
                                if (!itemFrame.getItem().is(Items.WOOL.red())) return false;
                            }
                            default -> {
                                if (!itemFrame.getItem().is(Items.ARROW)) return false;
                            }
                        }
                    }
                    return true;
                })
                .findAny();

        currentSolution = solution.orElse(null);
        noSolution = solution.isEmpty();
        if (noSolution) {
            LOGGER.error("[WitchAddons Arrow Align] Failed to find a solution for Arrow Align device!");
        }
    }

    private static boolean shouldProcess() {
        Minecraft client = Minecraft.getInstance();
        return Devices.solveArrowAlign && Devices.inBoss() && client.level != null && client.player != null;
    }

    private static void reset() {
        currentSolution = null;
        noSolution = false;
    }

    private static final class Align {
        private static final int X = -1; // missing
        private static final int S = -2; // start
        private static final int E = -3; // end
        private static final int U = 7; // up
        private static final int D = 3; // down
        private static final int L = 5; // left
        private static final int R = 1; // right

        private static final List<int[]> SOLUTIONS = List.of(
                new int[]{
                        R, R, D, X, X,
                        U, X, D, X, X,
                        S, X, D, X, E,
                        X, X, D, X, U,
                        X, X, R, R, U},
                new int[]{
                        R, R, E, L, L,
                        U, X, X, X, U,
                        U, L, X, R, U,
                        X, U, X, U, X,
                        X, S, X, S, X},
                new int[]{
                        D, L, L, X, X,
                        D, X, U, X, X,
                        E, X, S, X, E,
                        X, X, D, X, U,
                        X, X, R, R, U},
                new int[]{
                        S, X, X, X, S,
                        D, X, X, X, D,
                        D, X, E, X, D,
                        D, X, U, X, D,
                        R, R, U, L, L},
                new int[]{
                        R, R, R, R, D,
                        U, X, X, X, D,
                        U, X, E, X, D,
                        U, X, U, X, D,
                        S, X, U, L, L},
                new int[]{
                        R, R, D, X, E,
                        U, X, D, X, U,
                        U, X, D, X, U,
                        U, X, D, X, U,
                        S, X, R, R, U},
                new int[]{
                        S, R, R, R, E,
                        X, X, X, X, X,
                        S, R, R, R, E,
                        X, X, X, X, X,
                        S, R, R, R, E},
                new int[]{
                        X, R, R, D, X,
                        X, U, X, D, X,
                        X, U, X, D, X,
                        X, U, X, D, X,
                        S, U, X, R, E},
                new int[]{
                        S, R, D, X, X,
                        X, X, R, R, E,
                        S, R, U, X, X,
                        X, X, R, R, E,
                        S, R, U, X, X}
        );
    }
}
