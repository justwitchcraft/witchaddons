/*
 * Ported from Odin (https://github.com/odtheking/Odin),
 * Copyright (c) 2025, odtheking, BSD 3-Clause License.
 */
package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.animal.wolf.WolfSoundVariant;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Alerts when you cast the Ragnarock or it gets cancelled. */
public final class Ragnarock {
    private static final String PREFIX = "§3WitchAddons §8»§r ";
    private static final Pattern CANCEL = Pattern.compile("Ragnarock was cancelled due to (?:being hit|taking damage)!");
    private static final Pattern STRENGTH = Pattern.compile("Strength: \\+(\\d+)");

    public static boolean enabled;
    public static boolean castAlert = true;
    public static boolean cancelAlert = true;
    public static boolean strengthGained = true;
    public static boolean announceStrength;

    private Ragnarock() {
    }

    public static void init() {
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            if (!overlay && enabled && cancelAlert) {
                String text = ChatFormatting.stripFormatting(message.getString());
                if (text != null && CANCEL.matcher(text).matches()) alert("§cRagnarock Cancelled!");
            }
            return true;
        });
    }

    /** Called on the main thread for every sound packet. Casting plays a wolf death sound at pitch 1.4920635. */
    public static void onSound(ClientboundSoundPacket packet) {
        if (!enabled || packet.getPitch() != 1.4920635f) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        ItemStack held = client.player.getMainHandItem();
        if (!"RAGNAROCK_AXE".equals(skyblockId(held))) return;

        var location = packet.getSound().value().location();
        boolean wolfDeath = false;
        for (WolfSoundVariant variant : SoundEvents.WOLF_SOUNDS.values()) {
            if (variant.adultSounds().deathSound().value().location().equals(location)) {
                wolfDeath = true;
                break;
            }
        }
        if (!wolfDeath) return;

        if (castAlert) alert("§aCasted Rag");
        if (strengthGained) {
            int gained = (int) (strength(held) * 1.5);
            client.player.sendSystemMessage(Component.literal(PREFIX + "§7Gained strength: §4" + gained));
            if (announceStrength) client.player.connection.sendCommand("pc Gained strength from Ragnarock: " + gained);
        }
    }

    private static void alert(String title) {
        Minecraft client = Minecraft.getInstance();
        client.gui.hud.setTitle(Component.literal(title));
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0f));
    }

    private static int strength(ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) return 0;
        for (Component line : lore.lines()) {
            String text = ChatFormatting.stripFormatting(line.getString());
            if (text == null || !text.startsWith("Strength:")) continue;
            Matcher matcher = STRENGTH.matcher(text);
            return matcher.find() ? Integer.parseInt(matcher.group(1)) : 0;
        }
        return 0;
    }

    private static String skyblockId(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getStringOr("id", "");
    }

    static void load(JsonObject root) {
        if (!root.has("ragnarock") || !root.get("ragnarock").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("ragnarock");
        enabled = bool(o, "enabled", enabled);
        castAlert = bool(o, "castAlert", castAlert);
        cancelAlert = bool(o, "cancelAlert", cancelAlert);
        strengthGained = bool(o, "strengthGained", strengthGained);
        announceStrength = bool(o, "announceStrength", announceStrength);
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("castAlert", castAlert);
        o.addProperty("cancelAlert", cancelAlert);
        o.addProperty("strengthGained", strengthGained);
        o.addProperty("announceStrength", announceStrength);
        root.add("ragnarock", o);
    }

    private static boolean bool(JsonObject o, String key, boolean fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsBoolean() : fallback;
    }
}
