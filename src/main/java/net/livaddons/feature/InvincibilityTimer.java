/*
 * Ported from Odin (https://github.com/odtheking/Odin),
 * Copyright (c) 2025, odtheking, BSD 3-Clause License.
 */
package net.livaddons.feature;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.livaddons.feature.dungeon.DungeonTeam;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Timers for Spirit Mask, Bonzo's Mask and Phoenix pet invincibility and cooldowns. */
public final class InvincibilityTimer {
    private static final Pattern COOLDOWN = Pattern.compile("^Cooldown: (\\d+)s$");
    private static final int ROW = 14;

    public static boolean enabled;
    public static boolean alert = true;
    public static boolean announce = true;
    public static boolean onlyInDungeons = true;
    public static boolean showSpirit = true;
    public static boolean showBonzo = true;
    public static boolean showPhoenix = true;
    public static boolean onlyInBoss;
    /** 0 = Always, 1 = Active or Cooldown, 2 = When Active, 3 = On Cooldown. */
    public static int showWhen;
    public static int equippedMaskColor = 0xFFAA00AA;
    public static boolean showOnItem;
    public static boolean durability;
    public static int cooldownColor = 0xC0262626;

    public static final String[] SHOW_WHEN = {"Always", "Active or Cooldown", "When Active", "On Cooldown"};

    public enum Type {
        SPIRIT("Spirit", "^Second Wind Activated! Your Spirit Mask saved your life!$", 60, 30,
                "9bbe721d7ad8ab965f08cbec0b834f779b5197f79da4aea3d13d253ece9dec2"),
        BONZO("Bonzo", "^Your (?:. )?Bonzo's Mask saved your life!$", 60, 180,
                "12716ecbf5b8da00b05f316ec6af61e8bd02805b21eb8e440151468dc656549c"),
        PHOENIX("Phoenix", "^Your Phoenix Pet saved you from certain death!$", 80, 60,
                "66b1b59bc890c9c97527787dde20600c8b86f6b9912d51a6bfcdb0e4c2aa3c97");

        final String label;
        final Pattern regex;
        final int maxInvincibility;
        final int maxCooldown;
        final String textureHash;
        ItemStack icon;
        long activeEnd;
        long cooldownEnd;
        int cooldownTicks;

        Type(String label, String regex, int maxInvincibility, int maxCooldown, String textureHash) {
            this.label = label;
            this.regex = Pattern.compile(regex);
            this.maxInvincibility = maxInvincibility;
            this.maxCooldown = maxCooldown;
            this.textureHash = textureHash;
        }

        int activeTime() {
            return (int) Math.max(0, activeEnd - TickTimers.serverTick());
        }

        int cooldown() {
            return (int) Math.max(0, cooldownEnd - TickTimers.serverTick());
        }

        float cooldownLeft() {
            return cooldownTicks == 0 ? 0f : cooldown() / (float) cooldownTicks;
        }

        void proc(Integer seconds) {
            long now = TickTimers.serverTick();
            cooldownTicks = (seconds != null ? seconds : maxCooldown) * 20;
            activeEnd = now + maxInvincibility;
            cooldownEnd = now + cooldownTicks;
        }

        void reset() {
            activeEnd = 0;
            cooldownEnd = 0;
            cooldownTicks = 0;
        }

        String timerText() {
            if (activeTime() > 0) return String.format(Locale.US, "%.2fs", activeTime() / 20f);
            if (cooldown() > 0) return String.format(Locale.US, "%.2fs", cooldown() / 20f);
            return "✔";
        }

        ItemStack icon() {
            if (icon == null) icon = skull(textureHash);
            return icon;
        }

        boolean shown() {
            return switch (this) {
                case SPIRIT -> showSpirit;
                case BONZO -> showBonzo;
                case PHOENIX -> showPhoenix;
            };
        }
    }

    public static final TickTimers.Hud HUD = new TickTimers.Hud("invincibilityHud", "Invincibility Timer",
            "Shows the invincibility time in the HUD.", true, 0.62f,
            InvincibilityTimer::paint, InvincibilityTimer::hudWidth, () -> Type.values().length * ROW);

    private static boolean inBoss;
    private static Object lastLevel;

    private InvincibilityTimer() {
    }

    public static void init() {
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            if (!overlay) onMessage(ChatFormatting.stripFormatting(message.getString()));
            return true;
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("livaddons", "invincibility_timer"),
                (graphics, delta) -> {
                    if (enabled && HUD.enabled) HUD.render(graphics, false);
                });
    }

    public static void tick(Minecraft client) {
        if (client.level != lastLevel) {
            lastLevel = client.level;
            inBoss = false;
            for (Type type : Type.values()) type.reset();
        }
    }

    private static void onMessage(String message) {
        if (message == null || !enabled) return;
        // Every boss except the Watcher talks once its fight starts.
        if (message.startsWith("[BOSS] ") && !message.startsWith("[BOSS] The Watcher")) inBoss = true;
        if (onlyInDungeons && !DungeonTeam.inDungeon()) return;

        for (Type type : Type.values()) {
            if (!type.regex.matcher(message).matches()) continue;
            type.proc(type == Type.BONZO ? helmetCooldown() : null);
            Minecraft client = Minecraft.getInstance();
            if (announce && client.player != null) {
                long used = java.util.Arrays.stream(Type.values()).filter(t -> t.cooldown() > 0).count();
                client.player.connection.sendCommand("pc " + type.label + " Procced! (" + used + "/" + Type.values().length + ")");
            }
            if (alert) {
                client.gui.hud.setTitle(Component.literal("§c" + type.label));
                client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0f));
            }
            return;
        }
    }

    /** The cooldown written on the worn Bonzo's Mask, which is shorter on upgraded masks. */
    private static Integer helmetCooldown() {
        var player = Minecraft.getInstance().player;
        if (player == null) return null;
        ItemLore lore = player.getItemBySlot(EquipmentSlot.HEAD).get(DataComponents.LORE);
        if (lore == null) return null;
        List<Component> lines = lore.lines();
        for (int i = lines.size() - 1; i >= 0; i--) {
            Matcher matcher = COOLDOWN.matcher(ChatFormatting.stripFormatting(lines.get(i).getString()));
            if (matcher.matches()) return Integer.parseInt(matcher.group(1));
        }
        return null;
    }

    // ---------------------------------------------------------------- HUD

    private static List<Type> visibleTypes() {
        List<Type> types = new ArrayList<>();
        for (Type type : Type.values()) {
            if (!type.shown()) continue;
            boolean show = switch (showWhen) {
                case 1 -> type.activeTime() > 0 || type.cooldown() > 0;
                case 2 -> type.activeTime() > 0;
                case 3 -> type.cooldown() > 0;
                default -> true;
            };
            if (show) types.add(type);
        }
        return types;
    }

    private static int hudWidth() {
        int max = 0;
        for (Type type : Type.values()) max = Math.max(max, Minecraft.getInstance().font.width(type.timerText()));
        return Math.max(20 + max, 20 + Minecraft.getInstance().font.width("00.00s"));
    }

    private static void paint(GuiGraphicsExtractor graphics, boolean preview) {
        if (preview) {
            draw(graphics, List.of(Type.values()));
            return;
        }
        if (onlyInDungeons && !DungeonTeam.inDungeon()) return;
        if (onlyInBoss && !inBoss) return;
        draw(graphics, visibleTypes());
    }

    private static void draw(GuiGraphicsExtractor graphics, List<Type> types) {
        var player = Minecraft.getInstance().player;
        String helmet = player == null ? "" : skyblockId(player.getItemBySlot(EquipmentSlot.HEAD));
        for (int index = 0; index < types.size(); index++) {
            Type type = types.get(index);
            graphics.item(type.icon(), 0, -1 + index * ROW);
            int y = index * ROW + 3;
            boolean equipped = type == Type.BONZO && (helmet.equals("BONZO_MASK") || helmet.equals("STARRED_BONZO_MASK"))
                    || type == Type.SPIRIT && (helmet.equals("SPIRIT_MASK") || helmet.equals("STARRED_SPIRIT_MASK"));
            if (equipped) graphics.fill(14, y, 15, y + 9, equippedMaskColor);
            int color = type.activeTime() == 0 && type.cooldown() == 0 ? 0xFF55FF55
                    : type.activeTime() > 0 ? 0xFFFFAA00 : 0xFFFF5555;
            graphics.text(Minecraft.getInstance().font, Component.literal(type.timerText()), 16, y, color);
        }
    }

    /** Draws the cooldown over Spirit and Bonzo masks in containers. */
    public static void renderSlot(GuiGraphicsExtractor graphics, Slot slot) {
        if (!enabled || !showOnItem) return;
        float percent = switch (skyblockId(slot.getItem())) {
            case "BONZO_MASK", "STARRED_BONZO_MASK" -> Type.BONZO.cooldownLeft();
            case "SPIRIT_MASK", "STARRED_SPIRIT_MASK" -> Type.SPIRIT.cooldownLeft();
            default -> 0f;
        };
        if (percent <= 0f) return;
        graphics.nextStratum();
        if (durability) {
            graphics.fill(slot.x + 2, slot.y + 13, slot.x + 14, slot.y + 15, 0xFF000000);
            graphics.fill(slot.x + 2, slot.y + 13, slot.x + 14 - (int) ((1 - percent) * 12), slot.y + 14, cooldownColor | 0xFF000000);
        } else {
            graphics.fill(slot.x, slot.y + (int) ((1 - percent) * 16), slot.x + 16, slot.y + 16, cooldownColor);
        }
    }

    private static String skyblockId(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getStringOr("id", "");
    }

    private static ItemStack skull(String textureHash) {
        String json = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + textureHash + "\"}}}";
        String value = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", value)));
        ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
        stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(
                new GameProfile(UUID.nameUUIDFromBytes(textureHash.getBytes(StandardCharsets.UTF_8)), "", properties)));
        return stack;
    }

    // ---------------------------------------------------------------- config

    static void load(JsonObject root) {
        if (!root.has("invincibilityTimer") || !root.get("invincibilityTimer").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("invincibilityTimer");
        enabled = bool(o, "enabled", enabled);
        alert = bool(o, "alert", alert);
        announce = bool(o, "announce", announce);
        onlyInDungeons = bool(o, "onlyInDungeons", onlyInDungeons);
        showSpirit = bool(o, "showSpirit", showSpirit);
        showBonzo = bool(o, "showBonzo", showBonzo);
        showPhoenix = bool(o, "showPhoenix", showPhoenix);
        onlyInBoss = bool(o, "onlyInBoss", onlyInBoss);
        showWhen = Math.clamp(integer(o, "showWhen", showWhen), 0, SHOW_WHEN.length - 1);
        equippedMaskColor = integer(o, "equippedMaskColor", equippedMaskColor);
        showOnItem = bool(o, "showOnItem", showOnItem);
        durability = bool(o, "durability", durability);
        cooldownColor = integer(o, "cooldownColor", cooldownColor);
        HUD.load(o);
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("alert", alert);
        o.addProperty("announce", announce);
        o.addProperty("onlyInDungeons", onlyInDungeons);
        o.addProperty("showSpirit", showSpirit);
        o.addProperty("showBonzo", showBonzo);
        o.addProperty("showPhoenix", showPhoenix);
        o.addProperty("onlyInBoss", onlyInBoss);
        o.addProperty("showWhen", showWhen);
        o.addProperty("equippedMaskColor", equippedMaskColor);
        o.addProperty("showOnItem", showOnItem);
        o.addProperty("durability", durability);
        o.addProperty("cooldownColor", cooldownColor);
        HUD.save(o);
        root.add("invincibilityTimer", o);
    }

    private static boolean bool(JsonObject o, String key, boolean fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsBoolean() : fallback;
    }

    private static int integer(JsonObject o, String key, int fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsInt() : fallback;
    }
}
