package net.livaddons.feature.storage;

import com.google.gson.JsonObject;
import net.livaddons.feature.ItemFinder;
import net.livaddons.feature.overlay.ContainerOverlays;
import net.livaddons.gui.clickgui.Draw;
import net.livaddons.gui.clickgui.Resolution;
import net.livaddons.gui.clickgui.Style;
import net.livaddons.gui.clickgui.TextInput;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shows all storage pages (ender chest pages and backpacks) in one overlay when opening storage. */
public final class StorageOverlay implements ContainerOverlays.Overlay {
    public static final StorageOverlay INSTANCE = new StorageOverlay();

    // settings
    public static boolean enabled;
    public static double scale = 1.0;
    public static int columns = 3;
    public static int maxHeight = 324;
    public static int scrollSpeed = 10;
    public static boolean retainScroll = true;

    private static final int SLOT_SIZE = 17;
    private static final int PADDING = 10;
    private static final int SEARCH_HEIGHT = 16;
    private static final int SEARCH_SPACE = SEARCH_HEIGHT + 6;
    private static final int PAGE_WIDTH = SLOT_SIZE * 9 + 4;
    private static final int SCROLL_BAR_WIDTH = 8;
    private static final int SCROLL_BAR_HEIGHT = 16;
    private static final int PLAYER_WIDTH = SLOT_SIZE * 9 + 6;
    private static final int PLAYER_HEIGHT = SLOT_SIZE * 4 + 18;

    private static final int MENU_BG = 0xFF18181B;
    private static final int MENU_BORDER = 0xFF3C3C41;
    private static final int SLOT_BG = Style.argb(50, 50, 55, 200);
    private static final int CELL_BG = 0xFF1E1E22;
    private static final int CELL_BORDER = 0xFF37373C;
    private static final int SCROLL_BG = Style.argb(30, 30, 35, 180);
    private static final int SCROLL_KNOB = 0xFF787882;
    private static final int SEARCH_DIM = Style.argb(24, 24, 27, 200);

    private static final Pattern ENDER_CHEST = Pattern.compile("^Ender Chest (?:✦ )?\\(([1-9])/[1-9]\\)$");
    private static final Pattern BACKPACK = Pattern.compile("^.+Backpack (?:✦ )?\\(Slot #([0-9]+)\\)$");

    /** page index (0-8 ender chest, 9+ backpacks) -> contents, or null when the page exists but was never opened. */
    private static TreeMap<Integer, List<ItemStack>> pages = new TreeMap<>();
    private static boolean loaded;
    private static boolean dirty;
    private static long lastSave;

    private static float scroll;
    private static float scrollTarget;
    private static int lastInnerHeight;
    private static boolean draggingScroll;
    private static float scrollDragOffset;
    private static Object lastScreen;
    private static Slot hoveredSlot;
    private static Integer pendingCenter;

    /** Ticks without a storage menu before the search is cleared, so it survives switching pages. */
    private static final int SEARCH_KEEP_TICKS = 20;
    private static String query = "";
    private static final TextInput SEARCH = new TextInput(() -> query, StorageOverlay::setQuery);
    private static final Map<ItemStack, Boolean> MATCHES = new IdentityHashMap<>();
    private static int activePage = -1;
    private static int closedTicks;

    static {
        SEARCH.maxLength = 64;
        SEARCH.height = SEARCH_HEIGHT;
    }

    private StorageOverlay() {}

    // ------------------------------------------------------------------ menu detection

    /** -1 = storage overview, >= 0 = a storage page, null = not a storage menu. */
    private static Integer storagePage(AbstractContainerScreen<?> screen) {
        if (!(screen.getMenu() instanceof ChestMenu)) return null;
        String title = screen.getTitle().getString();
        if (title.equals("Storage")) return -1;
        Matcher ender = ENDER_CHEST.matcher(title);
        if (ender.find()) return Integer.parseInt(ender.group(1)) - 1;
        Matcher backpack = BACKPACK.matcher(title);
        if (backpack.find()) return Integer.parseInt(backpack.group(1)) - 1 + 9;
        return null;
    }

    static boolean isStorage(AbstractContainerScreen<?> screen) {
        return storagePage(screen) != null;
    }

    public static String pageName(int index) {
        return index < 9 ? "Ender Chest #" + (index + 1) : "Backpack #" + (index - 9 + 1);
    }

    public static void openPage(int index) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) return;
        connection.sendCommand(index >= 9 ? "backpack " + (index - 9 + 1) : "enderchest " + (index + 1));
    }

    // ------------------------------------------------------------------ data

    private static void saveContent(ChestMenu menu, int page) {
        if (page == -1) {
            Item[] empty = {Items.STAINED_GLASS_PANE.red(), Items.STAINED_GLASS_PANE.brown(), Items.DYE.gray()};
            for (int i = 0; i < menu.slots.size() - 36; i++) {
                ItemStack stack = menu.slots.get(i).getItem();
                if (stack.isEmpty()) continue;
                Integer slot = i >= 9 && i < 18 ? Integer.valueOf(i - 9) : i >= 27 && i < 45 ? Integer.valueOf(i - 27 + 9) : null;
                if (slot == null) continue;
                boolean isEmpty = false;
                for (Item item : empty) if (stack.getItem() == item) isEmpty = true;
                if (pages.containsKey(slot)) {
                    if (isEmpty) {
                        pages.remove(slot);
                        dirty = true;
                    }
                } else if (!isEmpty) {
                    pages.put(slot, null);
                    dirty = true;
                }
            }
            return;
        }
        int end = menu.getRowCount() * 9;
        if (end <= 9) return;
        List<ItemStack> items = new ArrayList<>();
        for (int i = 9; i < end; i++) items.add(menu.slots.get(i).getItem().copy());
        List<ItemStack> previous = pages.get(page);
        if (previous == null || !sameItems(previous, items)) {
            pages.put(page, items);
            dirty = true;
        }
    }

    static boolean sameItems(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return true;
    }

    private static Path dataFile() {
        Minecraft mc = Minecraft.getInstance();
        return mc.gameDirectory.toPath().resolve("config").resolve("livaddons").resolve("storage")
                .resolve(mc.getUser().getProfileId() + ".nbt");
    }

    static RegistryOps<Tag> ops() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) return mc.level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        if (mc.getConnection() != null) return mc.getConnection().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        return null;
    }

    private static void loadData() {
        if (loaded) return;
        RegistryOps<Tag> ops = ops();
        if (ops == null) return;
        loaded = true;
        Path file = dataFile();
        if (!Files.exists(file)) return;
        try {
            CompoundTag root = NbtIo.readCompressed(file, NbtAccounter.uncompressedQuota());
            TreeMap<Integer, List<ItemStack>> data = new TreeMap<>();
            for (int i = 0; i < 27; i++) {
                String key = i + "_inv";
                if (!root.contains(key)) continue;
                ListTag list = root.getListOrEmpty(key);
                List<ItemStack> items = new ArrayList<>();
                for (Tag tag : list) {
                    items.add(ItemStack.OPTIONAL_CODEC.parse(ops, tag).result().orElse(ItemStack.EMPTY));
                }
                data.put(i, items);
            }
            pages = data;
        } catch (Exception e) {
            System.err.println("[WitchAddons] Could not load storage: " + e.getMessage());
        }
    }

    private static void saveData() {
        RegistryOps<Tag> ops = ops();
        if (ops == null) return;
        try {
            CompoundTag root = new CompoundTag();
            for (Map.Entry<Integer, List<ItemStack>> entry : pages.entrySet()) {
                if (entry.getValue() == null) continue;
                ListTag list = new ListTag();
                for (ItemStack stack : entry.getValue()) {
                    list.add(ItemStack.OPTIONAL_CODEC.encodeStart(ops, stack).result().orElse(new CompoundTag()));
                }
                root.put(entry.getKey() + "_inv", list);
            }
            Path file = dataFile();
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            NbtIo.writeCompressed(root, temp);
            Files.move(temp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            System.err.println("[WitchAddons] Could not save storage: " + e.getMessage());
        }
    }

    /**
     * Records the contents of an open storage menu even when the overlay is turned off, so features such as
     * Item Finder know what is in each page. Skips menus whose contents have not arrived from the server yet.
     */
    public static void track(AbstractContainerScreen<?> screen) {
        Integer page = storagePage(screen);
        if (page == null || !contentsArrived(screen.getMenu())) return;
        loadData();
        if (!loaded) return;
        saveContent((ChestMenu) screen.getMenu(), page);
    }

    /** Hypixel can send contents with state id 0, so any item in the container also counts as arrived. */
    static boolean contentsArrived(AbstractContainerMenu menu) {
        if (menu.getStateId() != 0) return true;
        for (Slot slot : menu.slots) {
            if (!(slot.container instanceof Inventory) && slot.hasItem()) return true;
        }
        return false;
    }

    /** Saved storage pages: index (0-8 ender chest, 9+ backpacks) to items, null when never opened. */
    public static Map<Integer, List<ItemStack>> savedPages() {
        loadData();
        return java.util.Collections.unmodifiableMap(pages);
    }

    public static void tick(Minecraft client) {
        if (client.gui.screen() instanceof AbstractContainerScreen<?> screen && storagePage(screen) != null) {
            closedTicks = 0;
        } else if (closedTicks < SEARCH_KEEP_TICKS && ++closedTicks == SEARCH_KEEP_TICKS) {
            query = "";
            MATCHES.clear();
            SEARCH.reset();
        }
        if (dirty && System.currentTimeMillis() - lastSave > 2000) {
            dirty = false;
            lastSave = System.currentTimeMillis();
            saveData();
        }
    }

    // ------------------------------------------------------------------ search

    private static void setQuery(String value) {
        if (value.equals(query)) return;
        query = value;
        MATCHES.clear();
        scroll = scrollTarget = 0;
    }

    private static boolean searching() {
        return !query.isBlank();
    }

    /** True while the search bar is taking keyboard input, so polled keybinds should be ignored. */
    public static boolean isTyping() {
        return SEARCH.listening && Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen
                && INSTANCE.isActive(screen);
    }

    private static boolean matches(ItemStack stack) {
        return !stack.isEmpty()
                && MATCHES.computeIfAbsent(stack, s -> ItemFinder.matches(ItemFinder.searchText(s), query));
    }

    private static boolean pageMatches(List<ItemStack> items) {
        if (items == null) return false;
        for (ItemStack stack : items) if (matches(stack)) return true;
        return false;
    }

    /** Pages to show: all of them, or while searching those with a match plus the open page. */
    private static Map<Integer, List<ItemStack>> visiblePages() {
        if (!searching()) return pages;
        TreeMap<Integer, List<ItemStack>> visible = new TreeMap<>();
        for (Map.Entry<Integer, List<ItemStack>> entry : pages.entrySet()) {
            if (entry.getKey() == activePage || pageMatches(entry.getValue())) visible.put(entry.getKey(), entry.getValue());
        }
        return visible;
    }

    private static void drawSearch(GuiGraphicsExtractor g, Layout l) {
        SEARCH.x = l.panelX;
        SEARCH.y = l.y + PADDING;
        SEARCH.width = l.innerWidth;
        Draw.rect(g, SEARCH.x, SEARCH.y, SEARCH.width, SEARCH.height, CELL_BG);
        Draw.border(g, SEARCH.x, SEARCH.y, SEARCH.width, SEARCH.height, SEARCH.listening ? Style.accent() : CELL_BORDER);
        if (query.isEmpty() && !SEARCH.listening) {
            Draw.text(g, "Search items...", SEARCH.x + 4, SEARCH.y + 4, Style.GRAY);
        } else {
            SEARCH.draw(g);
        }
    }

    private static void drawNoMatches(GuiGraphicsExtractor g, Layout l) {
        int unopened = 0;
        for (List<ItemStack> items : pages.values()) {
            if (items == null) unopened++;
            else if (pageMatches(items)) return;
        }
        String text = unopened == 0 ? "No matches" : "No matches (" + unopened + " not opened yet)";
        Draw.text(g, text, SEARCH.x + SEARCH.width - Draw.width(text) - 4, SEARCH.y + 4, Style.GRAY);
    }

    // ------------------------------------------------------------------ layout

    private static final class Layout {
        final float screenW = Resolution.width / (float) scale;
        final float screenH = Resolution.height / (float) scale;
        final int cols = Math.max(1, Math.min(columns, (int) ((screenW - PADDING) / (PAGE_WIDTH + PADDING))));
        final int innerWidth = PAGE_WIDTH * cols + (cols - 1) * PADDING;
        final int overviewWidth = innerWidth + 3 * PADDING + SCROLL_BAR_WIDTH;
        final int x = (int) (screenW / 2 - overviewWidth / 2f);
        final int overviewHeight = (int) Math.min(screenH - PLAYER_HEIGHT - Math.min(80, screenH / 10), maxHeight);
        final int innerHeight = overviewHeight - PADDING * 2 - SEARCH_SPACE;
        final int y = (int) (screenH / 2 - (overviewHeight + PLAYER_HEIGHT) / 2f);
        final int playerX = (int) (screenW / 2 - PLAYER_WIDTH / 2f);
        final int playerY = y + overviewHeight + 2;
        final int panelX = x + PADDING;
        final int panelY = y + PADDING + SEARCH_SPACE;
        final int scrollBarX = x + PADDING + innerWidth + PADDING;
    }

    private interface PageConsumer {
        void accept(int x, int y, int height, int page, List<ItemStack> items);
    }

    private static int pageHeight(List<ItemStack> items) {
        return items == null ? 18 : (items.size() / 9) * SLOT_SIZE + 6 + Draw.font().lineHeight;
    }

    private static void forEachPage(Layout l, PageConsumer consumer) {
        int yOffset = -(int) scroll;
        int col = 0;
        int rowHeight = 0;
        for (Map.Entry<Integer, List<ItemStack>> entry : visiblePages().entrySet()) {
            int height = pageHeight(entry.getValue());
            rowHeight = Math.max(rowHeight, height);
            consumer.accept(l.panelX + (PAGE_WIDTH + PADDING) * col, l.panelY + yOffset, height, entry.getKey(), entry.getValue());
            col++;
            if (col >= l.cols) {
                yOffset += rowHeight;
                col = 0;
                rowHeight = 0;
            }
        }
        lastInnerHeight = rowHeight + yOffset + (int) scroll;
    }

    private static float maxScroll(Layout l) {
        return Math.max(0f, lastInnerHeight + 6 - l.innerHeight);
    }

    private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static List<Slot> chestSlots(AbstractContainerMenu menu) {
        int end = menu instanceof ChestMenu chest ? chest.getRowCount() * 9 : menu.slots.size() - 36;
        return end <= 9 ? List.of() : menu.slots.subList(9, end);
    }

    private static int[] playerSlotPos(Layout l, int index) {
        int baseX = l.playerX + (PLAYER_WIDTH - 9 * SLOT_SIZE) / 2 - SLOT_SIZE / 2 + 1;
        int baseY = l.playerY + 8;
        if (index < 9) return new int[]{baseX + index * SLOT_SIZE, baseY + 3 * SLOT_SIZE + 4};
        return new int[]{baseX + (index % 9) * SLOT_SIZE, baseY + (index / 9 - 1) * SLOT_SIZE};
    }

    private static Slot playerSlot(AbstractContainerMenu menu, int index) {
        for (Slot slot : menu.slots) {
            if (slot.container instanceof Inventory && slot.getContainerSlot() == index) return slot;
        }
        return null;
    }

    // ------------------------------------------------------------------ overlay

    @Override
    public boolean isActive(AbstractContainerScreen<?> screen) {
        return enabled && storagePage(screen) != null;
    }

    @Override
    public void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        loadData();
        Integer active = storagePage(screen);
        if (active == null) return;
        ChestMenu menu = (ChestMenu) screen.getMenu();
        saveContent(menu, active);
        activePage = active;
        if (lastScreen != screen) {
            lastScreen = screen;
            if (!retainScroll) scroll = scrollTarget = 0;
            if (active >= 0) pendingCenter = active;
        }

        Layout l = new Layout();
        scroll += (scrollTarget - scroll) * 0.4f;
        if (Math.abs(scrollTarget - scroll) < 0.5f) scroll = scrollTarget;

        Resolution.push(g);
        g.pose().scale((float) scale, (float) scale);
        int mx = (int) (Resolution.mouse(mouseX) / scale);
        int my = (int) (Resolution.mouse(mouseY) / scale);
        if (draggingScroll) updateScrollDrag(l, my);
        hoveredSlot = null;
        ItemStack tooltip = null;

        Draw.rect(g, l.x, l.y, l.overviewWidth, l.overviewHeight, MENU_BG);
        Draw.border(g, l.x, l.y, l.overviewWidth, l.overviewHeight, MENU_BORDER);

        drawSearch(g, l);
        if (searching()) drawNoMatches(g, l);

        if (pendingCenter != null) centerOn(l, pendingCenter);

        List<Slot> slots = chestSlots(menu);
        g.enableScissor(l.panelX, l.panelY, l.panelX + l.innerWidth + 2, l.panelY + l.innerHeight);
        final ItemStack[] hoveredStack = {null};
        forEachPage(l, (x, y, height, page, items) -> {
            if (y + height < l.panelY || y > l.panelY + l.innerHeight) return;
            ItemStack hit = drawPage(g, l, x, y, page, items, page == activePage ? slots : null, mx, my);
            if (hit != null) hoveredStack[0] = hit;
        });
        g.disableScissor();
        if (hoveredStack[0] != null) tooltip = hoveredStack[0];

        // scrollbar
        float max = maxScroll(l);
        if (searching()) scrollTarget = Math.min(scrollTarget, max);
        if (max > 0) {
            Draw.rect(g, l.scrollBarX, l.panelY, SCROLL_BAR_WIDTH, l.innerHeight, SCROLL_BG);
            float knobY = l.panelY + scroll / max * (l.innerHeight - SCROLL_BAR_HEIGHT);
            Draw.rect(g, l.scrollBarX, knobY, SCROLL_BAR_WIDTH, SCROLL_BAR_HEIGHT, SCROLL_KNOB);
        }

        // player inventory
        ItemStack playerHover = drawPlayerInventory(g, l, menu, mx, my);
        if (playerHover != null) tooltip = playerHover;

        // carried item
        ItemStack carried = menu.getCarried();
        if (!carried.isEmpty()) {
            g.item(carried, mx - 8, my - 8);
            g.itemDecorations(Draw.font(), carried, mx - 8, my - 8);
        }
        Resolution.pop(g);

        if (tooltip != null && carried.isEmpty()) g.setTooltipForNextFrame(Draw.font(), tooltip, mouseX, mouseY);
    }

    private static void centerOn(Layout l, int target) {
        int y = 0;
        float center = -1;
        int col = 0;
        int rowHeight = 0;
        boolean inRow = false;
        for (Map.Entry<Integer, List<ItemStack>> entry : visiblePages().entrySet()) {
            rowHeight = Math.max(rowHeight, pageHeight(entry.getValue()));
            if (entry.getKey() == target) inRow = true;
            col++;
            if (col >= l.cols) {
                if (inRow) center = y + rowHeight / 2f - l.innerHeight / 2f;
                y += rowHeight;
                col = 0;
                rowHeight = 0;
                inRow = false;
            }
        }
        if (inRow) center = y + rowHeight / 2f - l.innerHeight / 2f;
        y += rowHeight;
        pendingCenter = null;
        if (center < 0) return;
        scroll = scrollTarget = Math.max(0f, Math.min(center, Math.max(0f, y + 6f - l.innerHeight)));
    }

    private static void slotGrid(GuiGraphicsExtractor g, int x, int y, int rows) {
        int w = 9 * SLOT_SIZE;
        int h = rows * SLOT_SIZE;
        g.fill(x, y, x + w, y + h, CELL_BG);
        for (int col = 0; col <= 9; col++) g.fill(x + col * SLOT_SIZE, y, x + col * SLOT_SIZE + 1, y + h, CELL_BORDER);
        for (int row = 0; row <= rows; row++) g.fill(x, y + row * SLOT_SIZE, x + w, y + row * SLOT_SIZE + 1, CELL_BORDER);
    }

    /** Draws one page; returns the hovered stack (for the tooltip). */
    private static ItemStack drawPage(GuiGraphicsExtractor g, Layout l, int x, int y, int page, List<ItemStack> items,
                                      List<Slot> slots, int mx, int my) {
        if (items == null && slots == null) {
            Draw.rect(g, x, y, PAGE_WIDTH, 18, SLOT_BG);
            Draw.border(g, x, y, PAGE_WIDTH, 18, MENU_BORDER);
            Draw.text(g, "Click to load", x + 4, y + 5, 0xFFB4B4B4);
            return null;
        }
        int rows = items != null ? items.size() / 9 : Math.max(1, Math.min(5, slots.size() / 9));
        boolean isActive = slots != null;
        int slotsY = y + 5 + Draw.font().lineHeight;
        int pageHeight = rows * SLOT_SIZE + 8 + Draw.font().lineHeight;
        if (isActive) {
            Draw.border(g, x, y, PAGE_WIDTH + 1, pageHeight, Style.accent());
            Draw.border(g, x + 1, y + 1, PAGE_WIDTH - 1, pageHeight - 2, Style.accent());
            Draw.text(g, pageName(page), x + 6, y + 3, Style.accent());
        }
        slotGrid(g, x + 2, slotsY, rows);
        int count = items != null ? items.size() : slots.size();
        ItemStack hovered = null;
        for (int index = 0; index < count; index++) {
            int slotX = (index % 9) * SLOT_SIZE + x + 3;
            int slotY = (index / 9) * SLOT_SIZE + slotsY + 1;
            if (slotY + 16 < l.panelY || slotY > l.panelY + l.innerHeight) continue;
            Slot menuSlot = slots != null && index < slots.size() ? slots.get(index) : null;
            ItemStack stack = menuSlot != null ? menuSlot.getItem() : items.get(index);
            boolean slotHovered = inRect(mx, my, slotX - 1, slotY - 1, 18, 18)
                    && inRect(mx, my, l.panelX, l.panelY, l.innerWidth, l.innerHeight);
            if (!stack.isEmpty()) {
                g.item(stack, slotX, slotY);
                g.itemDecorations(Draw.font(), stack, slotX, slotY);
                // Match on the saved copy: the stack in the menu can change in place.
                if (searching() && !matches(items != null && index < items.size() ? items.get(index) : stack)) {
                    Draw.rect(g, slotX, slotY, 16, 16, SEARCH_DIM);
                }
                if (slotHovered) hovered = stack;
            }
            if (slotHovered) {
                Draw.rect(g, slotX, slotY, 16, 16, Style.argb(255, 255, 255, 50));
                if (menuSlot != null) hoveredSlot = menuSlot;
            }
        }
        return hovered;
    }

    private static ItemStack drawPlayerInventory(GuiGraphicsExtractor g, Layout l, AbstractContainerMenu menu, int mx, int my) {
        var player = Minecraft.getInstance().player;
        if (player == null) return null;
        var items = player.getInventory().getNonEquipmentItems();
        int[] inv = playerSlotPos(l, 9);
        int[] hot = playerSlotPos(l, 0);
        slotGrid(g, inv[0] - 1, inv[1] - 1, 3);
        slotGrid(g, hot[0] - 1, hot[1] - 1, 1);
        ItemStack hovered = null;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = items.get(i);
            int[] pos = playerSlotPos(l, i);
            boolean slotHovered = inRect(mx, my, pos[0] - 1, pos[1] - 1, 18, 18);
            if (!stack.isEmpty()) {
                g.item(stack, pos[0], pos[1]);
                g.itemDecorations(Draw.font(), stack, pos[0], pos[1]);
                if (slotHovered) hovered = stack;
            }
            if (slotHovered) {
                Draw.rect(g, pos[0], pos[1], 16, 16, Style.argb(255, 255, 255, 50));
                Slot slot = playerSlot(menu, i);
                if (slot != null) hoveredSlot = slot;
            }
        }
        return hovered;
    }

    // ------------------------------------------------------------------ input

    private static void dispatch(AbstractContainerMenu menu, Slot slot, int button, ContainerInput input) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameMode == null || mc.player == null) return;
        mc.gameMode.handleContainerInput(menu.containerId, slot.index, button, input, mc.player);
    }

    @Override
    public boolean mouseClicked(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
        Integer active = storagePage(screen);
        if (active == null) return false;
        int button = event.button();
        if (button > 2) return true;
        Layout l = new Layout();
        double mx = Resolution.mouse(event.x()) / scale;
        double my = Resolution.mouse(event.y()) / scale;
        AbstractContainerMenu menu = screen.getMenu();
        boolean shift = (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;

        if (SEARCH.mouseClicked(mx, my, button)) return true;

        if (hoveredSlot != null && inRect(mx, my, 0, 0, (int) l.screenW, (int) l.screenH)) {
            ContainerInput input = button == 2 ? ContainerInput.CLONE : shift ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP;
            dispatch(menu, hoveredSlot, button, input);
            return true;
        }

        if (inRect(mx, my, l.panelX, l.panelY, l.innerWidth, l.innerHeight)) {
            if (button != 0) return true;
            final Integer[] clicked = {null};
            forEachPage(l, (x, y, height, page, items) -> {
                if (page != active && inRect(mx, my, x, y, PAGE_WIDTH, height)) clicked[0] = page;
            });
            if (clicked[0] != null) {
                Style.click(1f);
                openPage(clicked[0]);
            }
            return true;
        }

        if (button == 0 && maxScroll(l) > 0 && inRect(mx, my, l.scrollBarX - 3, l.panelY, SCROLL_BAR_WIDTH + 6, l.innerHeight)) {
            float knobY = l.panelY + scroll / maxScroll(l) * (l.innerHeight - SCROLL_BAR_HEIGHT);
            boolean onKnob = my >= knobY && my <= knobY + SCROLL_BAR_HEIGHT;
            scrollDragOffset = onKnob ? (float) (my - knobY) : SCROLL_BAR_HEIGHT / 2f;
            draggingScroll = true;
            updateScrollDrag(l, (int) my);
            return true;
        }

        // click outside the chest drops the carried item, like vanilla
        if (!menu.getCarried().isEmpty() && !inRect(mx, my, l.x, l.y, l.overviewWidth, l.overviewHeight + PLAYER_HEIGHT)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.gameMode != null && mc.player != null) {
                mc.gameMode.handleContainerInput(menu.containerId, -999, button, ContainerInput.PICKUP, mc.player);
            }
        }
        return true;
    }

    private static void updateScrollDrag(Layout l, int my) {
        float travel = l.innerHeight - SCROLL_BAR_HEIGHT;
        if (travel <= 0) return;
        scroll = scrollTarget = Math.max(0f, Math.min(1f, (my - l.panelY - scrollDragOffset) / travel)) * maxScroll(l);
    }

    @Override
    public boolean mouseReleased(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
        draggingScroll = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(AbstractContainerScreen<?> screen, double mouseX, double mouseY, double vertical) {
        Layout l = new Layout();
        scrollTarget = (float) Math.max(0, Math.min(scrollTarget - vertical * scrollSpeed, maxScroll(l)));
        return true;
    }

    @Override
    public boolean keyPressed(AbstractContainerScreen<?> screen, KeyEvent event) {
        if (SEARCH.keyPressed(event.key(), event.modifiers())) return true;
        if (event.key() == GLFW.GLFW_KEY_F && (event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
            SEARCH.listening = true;
            return true;
        }
        Minecraft mc = Minecraft.getInstance();
        if (hoveredSlot == null) return false;
        for (int i = 0; i < 9; i++) {
            if (mc.options.keyHotbarSlots[i].matches(event)) {
                dispatch(screen.getMenu(), hoveredSlot, i, ContainerInput.SWAP);
                return true;
            }
        }
        if (mc.options.keyDrop.matches(event)) {
            boolean ctrl = (event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0;
            dispatch(screen.getMenu(), hoveredSlot, ctrl ? 1 : 0, ContainerInput.THROW);
            return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(AbstractContainerScreen<?> screen, CharacterEvent event) {
        return SEARCH.charTyped((char) event.codepoint());
    }

    // ------------------------------------------------------------------ settings

    public static void load(JsonObject root) {
        if (!root.has("storageOverlay") || !root.get("storageOverlay").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("storageOverlay");
        enabled = o.has("enabled") && o.get("enabled").getAsBoolean();
        if (o.has("scale")) scale = o.get("scale").getAsDouble();
        if (o.has("columns")) columns = o.get("columns").getAsInt();
        if (o.has("maxHeight")) maxHeight = o.get("maxHeight").getAsInt();
        if (o.has("scrollSpeed")) scrollSpeed = o.get("scrollSpeed").getAsInt();
        if (o.has("retainScroll")) retainScroll = o.get("retainScroll").getAsBoolean();
    }

    public static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("scale", scale);
        o.addProperty("columns", columns);
        o.addProperty("maxHeight", maxHeight);
        o.addProperty("scrollSpeed", scrollSpeed);
        o.addProperty("retainScroll", retainScroll);
        root.add("storageOverlay", o);
    }
}
