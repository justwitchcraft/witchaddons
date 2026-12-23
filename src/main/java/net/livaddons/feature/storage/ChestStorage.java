package net.livaddons.feature.storage;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.livaddons.feature.DiscordRpc;
import net.livaddons.feature.ItemFinder;
import net.livaddons.feature.RenderBox;
import net.livaddons.feature.ScoreboardUtils;
import net.livaddons.gui.clickgui.Style;
import net.livaddons.util.HypixelUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Remembers what is inside the chests, barrels and shulker boxes the player opens, for Item Finder.
 * On Hypixel only chests on the player's own island are kept, separately for each SkyBlock profile.
 */
public final class ChestStorage {
    private static final Pattern PROFILE_ID = Pattern.compile("^Profile ID: ([0-9a-fA-F-]{36})$");
    /** A menu opened later than this after clicking a chest does not belong to that chest. */
    private static final int CLICK_TIMEOUT_TICKS = 40;
    /** Time for a new world and its scoreboard to load before missing chests are forgotten. */
    private static final int WORLD_SETTLE_TICKS = 200;
    /** A chest still without contents after this long is really empty. */
    private static final int EMPTY_AFTER_TICKS = 20;
    private static final long HIGHLIGHT_MS = 60_000;

    /** Keeps the encoded items next to the stacks, because stacks can only be encoded on the server they came from. */
    public record Chest(BlockPos pos, String dimension, List<ItemStack> items, ListTag encoded) {
        public String coords() {
            return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
        }

        private String key() {
            return keyOf(dimension, pos);
        }
    }

    /** World key -> chest key -> chest. */
    private static final Map<String, Map<String, Chest>> worlds = new HashMap<>();
    private static boolean loaded;
    private static boolean dirty;
    private static long lastSave;

    private static String profileId;
    private static BlockPos clickedPos;
    private static int clickAge;
    private static Object lastScreen;
    private static BlockPos openPos;
    private static int openTicks;
    /** Why the open chest has not been saved, or null when it has. */
    private static String skipReason;
    private static Object lastLevel;
    private static int levelTicks;

    private static Chest highlighted;
    private static long highlightUntil;

    private ChestStorage() {
    }

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            String text = ChatFormatting.stripFormatting(message.getString());
            if (text == null) return;
            Matcher m = PROFILE_ID.matcher(text.trim());
            if (m.matches()) profileId = m.group(1).toLowerCase(Locale.ROOT);
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() && ItemFinder.enabled) {
                clickedPos = isContainer(level.getBlockState(hit.getBlockPos())) ? hit.getBlockPos().immutable() : null;
                clickAge = 0;
            }
            return InteractionResult.PASS;
        });
    }

    // ------------------------------------------------------------------ worlds

    /** Which set of chests belongs to the current world, or null when unknown. */
    private static String worldKey(Minecraft client) {
        if (client.level == null) return null;
        if (HypixelUtil.isOnHypixel()) return profileId == null ? null : "hypixel:" + profileId;
        if (client.getSingleplayerServer() != null) {
            return "singleplayer:" + client.getSingleplayerServer().getWorldPath(LevelResource.ROOT).normalize().getFileName();
        }
        ServerData server = client.getCurrentServer();
        return server == null || server.ip == null ? null : "server:" + server.ip.toLowerCase(Locale.ROOT);
    }

    /** True when chests in the current world stay where they are: any world except Hypixel lobbies and public islands. */
    private static boolean inOwnWorld(Minecraft client) {
        if (!HypixelUtil.isOnHypixel()) return true;
        String location = DiscordRpc.sidebarLocation(client);
        return location == null ? ScoreboardUtils.sidebarContains(client, "your island") : location.equals("Your Island");
    }

    private static String dimension(ClientLevel level) {
        return HypixelUtil.isOnHypixel() ? "" : level.dimension().identifier().toString();
    }

    private static String keyOf(String dimension, BlockPos pos) {
        return dimension + "@" + pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    // ------------------------------------------------------------------ blocks

    private static boolean isContainer(BlockState state) {
        return state.getBlock() instanceof ChestBlock || state.getBlock() instanceof BarrelBlock
                || state.getBlock() instanceof ShulkerBoxBlock;
    }

    /** The other half of a double chest, or null. */
    private static BlockPos otherHalf(BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
        return ChestBlock.getConnectedBlockPos(pos, state);
    }

    // ------------------------------------------------------------------ tracking

    public static void tick(Minecraft client) {
        if (dirty && System.currentTimeMillis() - lastSave > 2000) {
            dirty = false;
            lastSave = System.currentTimeMillis();
            saveData();
        }
        if (client.level != lastLevel) {
            lastLevel = client.level;
            levelTicks = 0;
            clickedPos = null;
        }
        if (client.level == null) return;
        levelTicks++;
        if (clickedPos != null && ++clickAge > CLICK_TIMEOUT_TICKS) clickedPos = null;

        if (client.gui.screen() instanceof AbstractContainerScreen<?> screen) {
            if (screen != lastScreen) {
                logSkipped();
                lastScreen = screen;
                openPos = clickedPos;
                openTicks = 0;
                clickedPos = null;
            }
            if (openPos != null) {
                openTicks++;
                skipReason = record(client, screen);
            }
        } else {
            logSkipped();
            lastScreen = null;
            openPos = null;
        }
        if (levelTicks > WORLD_SETTLE_TICKS && levelTicks % 40 == 0) forgetMissing(client);
    }

    private static void logSkipped() {
        if (skipReason != null && openPos != null) {
            System.out.println("[WitchAddons] Item Finder did not save the chest at " + openPos.toShortString()
                    + ": " + skipReason);
        }
        skipReason = null;
    }

    /** Saves the open chest. Returns why it could not be saved, or null when it was. */
    private static String record(Minecraft client, AbstractContainerScreen<?> screen) {
        AbstractContainerMenu menu = screen.getMenu();
        if (!StorageOverlay.contentsArrived(menu) && openTicks < EMPTY_AFTER_TICKS) return "contents have not arrived";
        BlockState state = client.level.getBlockState(openPos);
        BlockPos other = otherHalf(openPos, state);
        int size = menu.slots.size() - 36;
        String title = screen.getTitle().getString();
        if (!(menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu) || title.equals("SkyBlock Menu")
                || StorageOverlay.isStorage(screen) || !isContainer(state)) {
            return "\"" + title + "\" is not a chest";
        }
        // The server can disagree with the client about which chests are joined; then trust the menu it opened.
        boolean chestTitle = title.equals("Chest") || title.equals("Large Chest");
        if (size != (other == null ? 27 : 54) && !(chestTitle && (size == 27 || size == 54))) {
            return "\"" + title + "\" has an unexpected size of " + size;
        }
        if (size == 27) other = null;
        if (!inOwnWorld(client)) return "not on your island, location is " + DiscordRpc.sidebarLocation(client);
        String world = worldKey(client);
        loadData();
        if (world == null) return "SkyBlock profile is not known yet";
        if (!loaded) return "saved chests are not loaded";

        // Both halves of a double chest share one entry.
        BlockPos pos = other != null && other.compareTo(openPos) < 0 ? other : openPos;
        BlockPos second = other == null ? null : pos.equals(openPos) ? other : openPos;
        String dimension = dimension(client.level);
        if (highlighted != null && highlighted.key().equals(keyOf(dimension, pos))) highlighted = null;

        List<ItemStack> items = new ArrayList<>();
        boolean empty = true;
        for (int i = 0; i < size; i++) {
            ItemStack stack = menu.slots.get(i).getItem();
            items.add(stack.copy());
            if (!stack.isEmpty()) empty = false;
        }
        Map<String, Chest> chests = worlds.computeIfAbsent(world, k -> new HashMap<>());
        if (second != null && chests.remove(keyOf(dimension, second)) != null) dirty = true;
        String key = keyOf(dimension, pos);
        if (empty) {
            if (chests.remove(key) != null) dirty = true;
            return null;
        }
        Chest previous = chests.get(key);
        if (previous != null && StorageOverlay.sameItems(previous.items(), items)) return null;
        RegistryOps<Tag> ops = StorageOverlay.ops();
        if (ops == null) return "item registry is not available";
        ListTag encoded = new ListTag();
        for (ItemStack stack : items) {
            encoded.add(ItemStack.OPTIONAL_CODEC.encodeStart(ops, stack).result().orElse(new CompoundTag()));
        }
        chests.put(key, new Chest(pos, dimension, items, encoded));
        dirty = true;
        return null;
    }

    /** Drops chests that were broken or moved, checking only chunks that are loaded. */
    private static void forgetMissing(Minecraft client) {
        if (!ItemFinder.enabled || !inOwnWorld(client)) return;
        Map<String, Chest> chests = worlds.get(worldKey(client));
        if (chests == null) return;
        String dimension = dimension(client.level);
        if (chests.values().removeIf(chest -> chest.dimension().equals(dimension)
                && client.level.getChunkSource().getChunk(chest.pos().getX() >> 4, chest.pos().getZ() >> 4,
                        ChunkStatus.FULL, false) != null
                && !isContainer(client.level.getBlockState(chest.pos())))) {
            dirty = true;
        }
    }

    /** Known chests of the current world, or of the current SkyBlock profile's island. */
    public static Collection<Chest> chests() {
        loadData();
        Map<String, Chest> chests = worlds.get(worldKey(Minecraft.getInstance()));
        return chests == null ? List.of() : chests.values();
    }

    // ------------------------------------------------------------------ highlight

    /** Marks a chest in the world for a minute, or until it is opened. */
    public static void highlight(Chest chest) {
        highlighted = chest;
        highlightUntil = System.currentTimeMillis() + HIGHLIGHT_MS;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        boolean here = inOwnWorld(client) && chest.dimension().equals(dimension(client.level));
        client.player.sendSystemMessage(Component.literal("§d[WitchAddons] §fChest at §b" + chest.coords()
                + (here ? "" : HypixelUtil.isOnHypixel() ? " §7(on your island)" : " §7(" + chest.dimension() + ")")));
    }

    public static List<RenderBox> collectBoxes(Minecraft client) {
        if (highlighted == null || client.level == null) return List.of();
        if (System.currentTimeMillis() > highlightUntil) {
            highlighted = null;
            return List.of();
        }
        if (!chests().contains(highlighted) || !inOwnWorld(client)
                || !highlighted.dimension().equals(dimension(client.level))) return List.of();
        AABB box = new AABB(highlighted.pos());
        BlockPos other = otherHalf(highlighted.pos(), client.level.getBlockState(highlighted.pos()));
        if (other != null) box = box.minmax(new AABB(other));
        return List.of(new RenderBox(box, Style.accent(), RenderBox.Style.FILLED_OUTLINE, true));
    }

    // ------------------------------------------------------------------ file

    private static Path dataFile() {
        Minecraft mc = Minecraft.getInstance();
        return mc.gameDirectory.toPath().resolve("config").resolve("livaddons").resolve("chests")
                .resolve(mc.getUser().getProfileId() + ".nbt");
    }

    private static void loadData() {
        if (loaded) return;
        RegistryOps<Tag> ops = StorageOverlay.ops();
        if (ops == null) return;
        loaded = true;
        Path file = dataFile();
        if (!Files.exists(file)) return;
        try {
            CompoundTag root = NbtIo.readCompressed(file, NbtAccounter.uncompressedQuota());
            for (String world : root.keySet()) {
                Map<String, Chest> chests = new HashMap<>();
                for (Tag tag : root.getListOrEmpty(world)) {
                    if (!(tag instanceof CompoundTag entry)) continue;
                    BlockPos pos = new BlockPos(entry.getIntOr("x", 0), entry.getIntOr("y", 0), entry.getIntOr("z", 0));
                    ListTag encoded = entry.getListOrEmpty("items");
                    List<ItemStack> items = new ArrayList<>();
                    for (Tag item : encoded) {
                        items.add(ItemStack.OPTIONAL_CODEC.parse(ops, item).result().orElse(ItemStack.EMPTY));
                    }
                    Chest chest = new Chest(pos, entry.getStringOr("dimension", ""), items, encoded);
                    chests.put(chest.key(), chest);
                }
                worlds.put(world, chests);
            }
        } catch (Exception e) {
            System.err.println("[WitchAddons] Could not load chests: " + e.getMessage());
        }
    }

    private static void saveData() {
        try {
            CompoundTag root = new CompoundTag();
            for (Map.Entry<String, Map<String, Chest>> world : worlds.entrySet()) {
                ListTag list = new ListTag();
                for (Chest chest : world.getValue().values()) {
                    CompoundTag entry = new CompoundTag();
                    entry.putInt("x", chest.pos().getX());
                    entry.putInt("y", chest.pos().getY());
                    entry.putInt("z", chest.pos().getZ());
                    entry.putString("dimension", chest.dimension());
                    entry.put("items", chest.encoded());
                    list.add(entry);
                }
                root.put(world.getKey(), list);
            }
            Path file = dataFile();
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            NbtIo.writeCompressed(root, temp);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            System.err.println("[WitchAddons] Could not save chests: " + e.getMessage());
        }
    }
}
