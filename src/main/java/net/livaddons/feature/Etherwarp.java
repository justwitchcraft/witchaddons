package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.livaddons.mixin.LocalPlayerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.WallSkullBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * Shows where Etherwarp will take you.
 * Ported from Odin (https://github.com/odtheking/Odin), Copyright (c) 2025, odtheking, BSD 3-Clause License.
 */
public final class Etherwarp {
    public static boolean enabled;
    public static boolean showGuess = true;
    public static int successColor = 0xFF55FF55;
    public static boolean showFail = true;
    public static int failColor = 0xFFFF5555;
    /** 0 = Filled, 1 = Outline, 2 = Filled Outline. */
    public static int boxStyle = 2;
    public static boolean useServerPosition;
    public static boolean fullBlock;
    public static boolean throughWalls = true;

    private static final int AIR = 1;
    private static final int PASSABLE = 2;
    private static final int OBSTRUCTS = 4;
    private static final int STAND_OFFSET_SHIFT = 3;
    private static int[] blockFlags;

    private Etherwarp() {
    }

    private record EtherPos(boolean succeeded, BlockPos pos) {
        static final EtherPos NONE = new EtherPos(false, null);
    }

    public static List<RenderBox> collectBoxes(Minecraft client) {
        if (!enabled || !showGuess || client.gui.screen() != null) return List.of();
        LocalPlayer player = client.player;
        ClientLevel level = client.level;
        if (player == null || level == null) return List.of();

        CustomData data = player.getMainHandItem().get(DataComponents.CUSTOM_DATA);
        if (data == null) return List.of();
        CompoundTag tag = data.copyTag();
        boolean conduit = "ETHERWARP_CONDUIT".equals(tag.getStringOr("id", ""));
        if (tag.getIntOr("ethermerge", 0) != 1 && !conduit) return List.of();
        if (!player.isShiftKeyDown() && !conduit) return List.of();

        double distance = 57.0 + tag.getIntOr("tuned_transmission", 0);
        EtherPos ether;
        if (useServerPosition) {
            LocalPlayerAccessor last = (LocalPlayerAccessor) player;
            Vec3 position = new Vec3(last.livaddons$getXLast(), last.livaddons$getYLast(), last.livaddons$getZLast());
            ether = getEtherPos(level, player, position, distance, player.getLastSentInput().shift());
        } else {
            ether = getEtherPos(level, player, player.position(), distance, player.isCrouching());
        }
        if (ether.pos() == null || (!ether.succeeded() && !showFail)) return List.of();

        BlockPos pos = ether.pos();
        AABB box = new AABB(pos);
        if (!fullBlock) {
            VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
            if (!shape.isEmpty()) box = shape.bounds().move(pos);
        }
        RenderBox.Style style = switch (boxStyle) {
            case 0 -> RenderBox.Style.FILLED;
            case 1 -> RenderBox.Style.OUTLINE;
            default -> RenderBox.Style.FILLED_OUTLINE;
        };
        return List.of(new RenderBox(box, ether.succeeded() ? successColor : failColor, style, throughWalls));
    }

    private static EtherPos getEtherPos(ClientLevel level, LocalPlayer player, Vec3 position, double distance,
                                        boolean sneaking) {
        double eyeHeight = player.getPose() == Pose.SWIMMING ? 0.4 : sneaking ? 1.27 : 1.62;
        Vec3 start = position.add(0, eyeHeight, 0);
        Vec3 end = start.add(player.getLookAngle().scale(distance));
        return traverseVoxels(level, start, end);
    }

    /** Walks the voxels between start and end and returns the first block Etherwarp would stop at. */
    private static EtherPos traverseVoxels(ClientLevel level, Vec3 start, Vec3 end) {
        double x0 = start.x, y0 = start.y, z0 = start.z;
        double dirX = end.x - x0, dirY = end.y - y0, dirZ = end.z - z0;

        int x = (int) Math.floor(x0);
        int y = (int) Math.floor(y0);
        int z = (int) Math.floor(z0);

        int stepX = (int) Math.signum(dirX);
        int stepY = (int) Math.signum(dirY);
        int stepZ = (int) Math.signum(dirZ);

        double tDeltaX = Math.abs(1.0 / dirX);
        double tDeltaY = Math.abs(1.0 / dirY);
        double tDeltaZ = Math.abs(1.0 / dirZ);

        double tMaxX = (stepX < 0 ? x0 - x : x + 1 - x0) * tDeltaX;
        double tMaxY = (stepY < 0 ? y0 - y : y + 1 - y0) * tDeltaY;
        double tMaxZ = (stepZ < 0 ? z0 - z : z + 1 - z0) * tDeltaZ;

        int remaining = Math.abs((int) Math.floor(end.x) - x) + Math.abs((int) Math.floor(end.y) - y)
                + Math.abs((int) Math.floor(end.z) - z);

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        while (true) {
            LevelChunk chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
            if (chunk == null) return EtherPos.NONE;
            int flags = flagsOf(chunk.getBlockState(pos.set(x, y, z)));

            if ((flags & PASSABLE) == 0) {
                int feetY = y + (flags >>> STAND_OFFSET_SHIFT);
                boolean clear = !obstructs(chunk, new BlockPos(x, feetY, z))
                        && !obstructs(chunk, new BlockPos(x, feetY + 1, z));
                return new EtherPos(clear, pos.immutable());
            }

            if (remaining-- == 0) {
                return (flags & AIR) != 0 ? EtherPos.NONE : new EtherPos(false, pos.immutable());
            }

            if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
                tMaxX += tDeltaX;
                x += stepX;
            } else if (tMaxY <= tMaxZ) {
                tMaxY += tDeltaY;
                y += stepY;
            } else {
                tMaxZ += tDeltaZ;
                z += stepZ;
            }
        }
    }

    private static boolean obstructs(LevelChunk chunk, BlockPos pos) {
        return (flagsOf(chunk.getBlockState(pos)) & OBSTRUCTS) != 0;
    }

    private static int flagsOf(BlockState state) {
        if (blockFlags == null) {
            int[] flags = new int[Block.BLOCK_STATE_REGISTRY.size()];
            for (int id = 0; id < flags.length; id++) {
                BlockState s = Block.BLOCK_STATE_REGISTRY.byId(id);
                flags[id] = s == null ? 0 : computeFlags(s);
            }
            blockFlags = flags;
        }
        int id = Block.getId(state);
        return id >= 0 && id < blockFlags.length ? blockFlags[id] : 0;
    }

    private static int computeFlags(BlockState state) {
        Block block = state.getBlock();
        VoxelShape collision = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);

        boolean noHitbox = block instanceof SignBlock || block instanceof AbstractBannerBlock
                || block instanceof TripWireHookBlock || block instanceof BasePressurePlateBlock;
        boolean passable = !noHitbox && (block instanceof ButtonBlock || block instanceof SkullBlock
                || block instanceof WallSkullBlock || block instanceof LadderBlock || block instanceof BubbleColumnBlock
                || block instanceof FlowerPotBlock || block instanceof PistonHeadBlock || block instanceof LeverBlock
                || block instanceof NetherWartBlock || block instanceof ComparatorBlock
                || block instanceof RedstoneTorchBlock || block instanceof RepeaterBlock || collision.isEmpty());
        boolean blocksFeet = block instanceof SkullBlock || block instanceof WallSkullBlock
                || block instanceof ComparatorBlock || block instanceof RepeaterBlock
                || block instanceof FlowerPotBlock || block instanceof LadderBlock;
        int standOffset = Math.max(1, (int) Math.ceil(collision.isEmpty() ? 0 : collision.max(Direction.Axis.Y)));

        return (standOffset << STAND_OFFSET_SHIFT)
                | (state.isAir() ? AIR : 0)
                | (passable ? PASSABLE : 0)
                | ((!passable && !noHitbox) || blocksFeet ? OBSTRUCTS : 0);
    }

    static void load(JsonObject root) {
        if (!root.has("etherwarp") || !root.get("etherwarp").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("etherwarp");
        enabled = o.has("enabled") && o.get("enabled").getAsBoolean();
        if (o.has("showGuess")) showGuess = o.get("showGuess").getAsBoolean();
        if (o.has("successColor")) successColor = o.get("successColor").getAsInt();
        if (o.has("showFail")) showFail = o.get("showFail").getAsBoolean();
        if (o.has("failColor")) failColor = o.get("failColor").getAsInt();
        if (o.has("boxStyle")) boxStyle = Math.max(0, Math.min(2, o.get("boxStyle").getAsInt()));
        if (o.has("useServerPosition")) useServerPosition = o.get("useServerPosition").getAsBoolean();
        if (o.has("fullBlock")) fullBlock = o.get("fullBlock").getAsBoolean();
        if (o.has("throughWalls")) throughWalls = o.get("throughWalls").getAsBoolean();
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("showGuess", showGuess);
        o.addProperty("successColor", successColor);
        o.addProperty("showFail", showFail);
        o.addProperty("failColor", failColor);
        o.addProperty("boxStyle", boxStyle);
        o.addProperty("useServerPosition", useServerPosition);
        o.addProperty("fullBlock", fullBlock);
        o.addProperty("throughWalls", throughWalls);
        root.add("etherwarp", o);
    }
}
