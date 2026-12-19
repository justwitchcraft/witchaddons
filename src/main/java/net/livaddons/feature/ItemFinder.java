package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.livaddons.feature.storage.ChestStorage;
import net.livaddons.feature.storage.StorageOverlay;
import net.livaddons.gui.ItemFinderScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Press a key to search every item in your inventory, armor, ender chest, backpacks and island chests. */
public final class ItemFinder {
    /** Where an item is: the inventory, the armor slots, or a storage page (0-8 ender chest, 9+ backpacks). */
    public static final int INVENTORY = -1;
    public static final int ARMOR = -2;
    public static final int CHEST = -3;

    public static boolean enabled;
    public static int key = GLFW.GLFW_KEY_O;

    private static boolean wasDown;

    private ItemFinder() {
    }

    /** {@code chest} is set only when the location is {@link #CHEST}. */
    public record Entry(ItemStack stack, int location, ChestStorage.Chest chest, String searchText) {
        public String locationName() {
            if (location == INVENTORY) return "Inventory";
            if (location == ARMOR) return "Armor";
            if (location == CHEST) return "Chest at " + chest.coords();
            return StorageOverlay.pageName(location);
        }
    }

    public static void tick(Minecraft client) {
        if (!enabled) {
            wasDown = false;
            return;
        }
        // Keep storage contents up to date even when the Storage Overlay is turned off.
        if (client.gui.screen() instanceof AbstractContainerScreen<?> container) StorageOverlay.track(container);

        boolean canOpen = client.player != null && !StorageOverlay.isTyping()
                && (client.gui.screen() == null || (client.gui.screen() instanceof AbstractContainerScreen<?> open
                        && !(open.getFocused() instanceof net.minecraft.client.gui.components.EditBox)));
        boolean down = key >= 0 && GLFW.glfwGetKey(client.getWindow().handle(), key) == GLFW.GLFW_PRESS;
        if (down && !wasDown && canOpen) client.gui.setScreen(new ItemFinderScreen());
        wasDown = down;
    }

    /** Every known item: inventory and armor first, then storage pages in order, then chests. */
    public static List<Entry> collect() {
        List<Entry> entries = new ArrayList<>();
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            for (int i = 0; i < 36; i++) add(entries, player.getInventory().getItem(i), INVENTORY);
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                add(entries, player.getItemBySlot(slot), ARMOR);
            }
        }
        for (Map.Entry<Integer, List<ItemStack>> page : StorageOverlay.savedPages().entrySet()) {
            if (page.getValue() == null) continue;
            for (ItemStack stack : page.getValue()) add(entries, stack, page.getKey());
        }
        for (ChestStorage.Chest chest : ChestStorage.chests()) {
            for (ItemStack stack : chest.items()) add(entries, stack, CHEST, chest);
        }
        return entries;
    }

    private static void add(List<Entry> entries, ItemStack stack, int location) {
        add(entries, stack, location, null);
    }

    private static void add(List<Entry> entries, ItemStack stack, int location, ChestStorage.Chest chest) {
        if (stack == null || stack.isEmpty()) return;
        entries.add(new Entry(stack, location, chest, searchText(stack)));
    }

    /** Lowercase name and lore of an item without formatting codes. */
    public static String searchText(ItemStack stack) {
        StringBuilder text = new StringBuilder(stack.getHoverName().getString());
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore != null) for (Component line : lore.lines()) text.append('\n').append(line.getString());
        String clean = ChatFormatting.stripFormatting(text.toString());
        return clean == null ? "" : clean.toLowerCase(Locale.ROOT);
    }

    /** True when the text from {@link #searchText} contains every word of the query. */
    public static boolean matches(String searchText, String query) {
        for (String word : query.toLowerCase(Locale.ROOT).trim().split("\\s+")) {
            if (!searchText.contains(word)) return false;
        }
        return true;
    }

    /** Opens the place an item is stored in, or highlights it when it is in a chest. */
    public static void open(Entry entry) {
        Minecraft client = Minecraft.getInstance();
        if (entry.location() == CHEST) {
            client.gui.setScreen(null);
            ChestStorage.highlight(entry.chest());
        } else if (entry.location() >= 0) {
            StorageOverlay.openPage(entry.location());
        } else if (client.player != null) {
            client.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(client.player));
        }
    }

    static void load(JsonObject root) {
        if (!root.has("itemFinder") || !root.get("itemFinder").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("itemFinder");
        enabled = o.has("enabled") && o.get("enabled").getAsBoolean();
        if (o.has("key")) key = o.get("key").getAsInt();
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("key", key);
        root.add("itemFinder", o);
    }
}
