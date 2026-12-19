package net.livaddons.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class DioriteToGlass {
    /** Only diorite inside this box (inclusive) is replaced. */
    private static final int MIN_X = 37, MIN_Y = 169, MIN_Z = 32;
    private static final int MAX_X = 112, MAX_Y = 200, MAX_Z = 75;

    private static boolean active;

    private DioriteToGlass() {}

    public static boolean active() {
        return active;
    }

    /** The block to draw at this position. Called from chunk building threads. */
    public static BlockState replace(BlockState state, int x, int y, int z) {
        if (x < MIN_X || x > MAX_X || y < MIN_Y || y > MAX_Y || z < MIN_Z || z > MAX_Z
                || !FeatureSettings.dioriteToGlassEnabled()
                || !(state.is(Blocks.DIORITE) || state.is(Blocks.POLISHED_DIORITE))) return state;
        return Blocks.STAINED_GLASS.gray().defaultBlockState();
    }

    public static void tick(Minecraft client) {
        boolean next = FeatureSettings.dioriteToGlassEnabled()
                && client.level != null;
        if (next != active) {
            active = next;
            if (client.level != null) client.levelExtractor.allChanged();
        }
    }
}
