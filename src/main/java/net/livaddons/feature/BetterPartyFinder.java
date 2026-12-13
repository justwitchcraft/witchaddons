/*
 * Ported from Odin (https://github.com/odtheking/Odin),
 * Copyright (c) 2025, odtheking, BSD 3-Clause License.
 */
package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Provides stats when a player joins your party. Includes autokick functionality. */
public final class BetterPartyFinder {
    public static final String[] FLOORS = {"Entrance", "Floor 1", "Floor 2", "Floor 3", "Floor 4", "Floor 5", "Floor 6", "Floor 7"};
    private static final String PREFIX = "§3WitchAddons §8»§r ";

    public static boolean enabled;
    public static boolean statsDisplay = true;
    public static boolean sendKickLine = true;

    public static boolean autoKickToggle;
    public static int floor = 7;
    public static boolean mmToggle = true;
    public static boolean informKicked;
    public static int maximumSeconds = 400;
    public static int secretsMin;
    public static int magicalPowerReq = 1300;
    public static boolean apiOffKick;
    public static boolean kickCache = true;

    //https://regex101.com/r/XYnAVm/2
    private static final Pattern PF_REGEX = Pattern.compile("^Party Finder > (?:\\[.{1,7}])? ?(.{1,16}) joined the dungeon group! \\(.*\\)$");

    private static final Set<String> KICKED_LIST = new HashSet<>();
    private static final List<long[]> SCHEDULED_TICKS = new ArrayList<>();
    private static final List<Runnable> SCHEDULED_TASKS = new ArrayList<>();
    private static long ticks;

    private BetterPartyFinder() {
    }

    public static void clearCache() {
        KICKED_LIST.clear();
    }

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((component, overlay) -> {
            if (overlay || !enabled) return;
            if (!statsDisplay && !autoKickToggle) return;
            String message = ChatFormatting.stripFormatting(component.getString());
            if (message == null) return;
            Matcher m = PF_REGEX.matcher(message);
            if (!m.find()) return;
            String name = m.group(1);
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && name.equals(mc.player.getName().getString())) return;

            HypixelApi.getProfile(name).handle((profile, error) -> {
                mc.execute(() -> onProfile(name, profile, error));
                return null;
            });
        });
    }

    private static void onProfile(String name, HypixelApi.PlayerInfo profile, Throwable error) {
        if (statsDisplay) fetchAndDisplayCataStats(profile, error);
        if (sendKickLine) modMessage(Component.literal("§aPress to kick " + name).withStyle(style ->
                style.withClickEvent(new ClickEvent.RunCommand("/party kick " + name))));

        if (!autoKickToggle || !PartyTracker.isLeader()) return;
        if (kickCache && KICKED_LIST.contains(name)) {
            sendCommand("party kick " + name);
            modMessage("Kicked " + name + " since they have been kicked previously.");
            return;
        }

        List<String> kickedReasons = new ArrayList<>();

        HypixelApi.MemberData member = profile == null ? null : profile.memberData();
        if (member == null) {
            modMessage("Could not find member data for " + name);
            return;
        }

        HypixelApi.DungeonsData dungeons = member.dungeons;
        String floorName = (mmToggle ? "m" : "f") + floor;
        HypixelApi.DungeonTypeData dungeon = mmToggle ? dungeons.mastermode : dungeons.catacombs;
        Double pb = HypixelApi.numOrNull(dungeon.fastestTimeSPlus, String.valueOf(floor));
        if (pb != null) {
            if (maximumSeconds < pb / 1000)
                kickedReasons.add("Did not meet time req for " + floorName + ": " + HypixelApi.formatTime(pb.longValue(), 2)
                        + "/" + HypixelApi.formatTime(maximumSeconds * 1000L, 0));
        } else kickedReasons.add("Couldn't confirm completion status for " + floorName);

        long secrets = dungeons.secrets + member.bloodMobKills() / 4;
        if (secrets < (secretsMin * 1000L))
            kickedReasons.add("Did not meet secret req: " + HypixelApi.formatNumber(String.valueOf(secrets)) + "/" + secretsMin + "k");

        if (member.inventoryApi()) {
            int mp = member.magicalPower();
            if (mp < magicalPowerReq) kickedReasons.add("Did not meet mp req: " + mp + "/" + magicalPowerReq);
        } else if (apiOffKick) kickedReasons.add("Inventory API is off");

        if (!kickedReasons.isEmpty()) {
            if (informKicked) {
                schedule(6, () -> sendCommand("party kick " + name));
                sendCommand("pc Kicked " + name + " for: " + String.join(", ", kickedReasons));
            } else sendCommand("party kick " + name);

            KICKED_LIST.add(name);
            modMessage("Kicking " + name + " for: \n" + String.join(" \n", kickedReasons));
        }
    }

    public static void tick(Minecraft client) {
        ticks++;
        for (int i = 0; i < SCHEDULED_TICKS.size(); i++) {
            if (SCHEDULED_TICKS.get(i)[0] > ticks) continue;
            Runnable task = SCHEDULED_TASKS.remove(i);
            SCHEDULED_TICKS.remove(i);
            i--;
            task.run();
        }
    }

    private static void schedule(int delay, Runnable task) {
        SCHEDULED_TICKS.add(new long[]{ticks + delay});
        SCHEDULED_TASKS.add(task);
    }

    private static void sendCommand(String command) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.connection.sendCommand(command);
    }

    private static void modMessage(String message) {
        modMessage(Component.literal(message));
    }

    private static void modMessage(Component message) {
        modMessage(message, PREFIX);
    }

    private static void modMessage(Component message, String prefix) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.player.sendSystemMessage(Component.literal(prefix).append(message));
    }

    // ---- Catacombs stats display ----

    private static void fetchAndDisplayCataStats(HypixelApi.PlayerInfo profile, Throwable error) {
        if (error != null || profile == null) {
            Throwable cause = error;
            while (cause != null && cause.getCause() != null && cause.getMessage() != null && cause.getMessage().startsWith("java.")) cause = cause.getCause();
            modMessage("§c" + (cause == null ? "Unknown error" : cause.getMessage()));
            return;
        }
        HypixelApi.MemberData member = profile.memberData();
        if (member == null) {
            modMessage("§cNo profile found for §6" + profile.name + "§c!");
            return;
        }
        displayCataStats(profile.name, member);
    }

    private static void displayCataStats(String name, HypixelApi.MemberData member) {
        HypixelApi.DungeonsData dungeons = member.dungeons;
        MutableComponent text = Component.literal("§d§m" + " ".repeat(11) + "§r §b" + name + " §d§m" + " ".repeat(11) + "§r\n")
                .append(buildCataSecretsWatcherLine(dungeons, member.bloodMobKills()))
                .append(buildClassLevelsLine(dungeons))
                .append(buildFloorTimesLine(dungeons, member))
                .append(Component.literal("§d§m" + " ".repeat(27) + "§r"));
        modMessage(text, "");
    }

    private static MutableComponent hoverText(String text, Component hover) {
        return Component.literal(text).withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(hover)));
    }

    private static MutableComponent buildCataSecretsWatcherLine(HypixelApi.DungeonsData dungeons, int bloodMobKills) {
        HypixelApi.DungeonTypeData cata = dungeons.catacombs;
        String secrets = HypixelApi.formatNumber(String.valueOf(dungeons.secrets));
        String watcherKills = HypixelApi.formatNumber(String.valueOf(cata.watcherKillCount()));

        return hoverText("§7Cata: §e" + HypixelApi.toFixed(cata.level(), 2),
                Component.literal("§7Catacombs Level\n§7XP: §b" + HypixelApi.formatNumber(String.valueOf(cata.experience))))
                .append(hoverText(" §8| §7Secrets: §e" + secrets + " §8(§b" + HypixelApi.toFixed(dungeons.avrSecrets(), 1) + "§8)",
                        Component.literal("§7Total Secrets: §e" + secrets + "\n§7Total Runs: §b" + dungeons.totalRuns()
                                + "\n§7Average: §a" + HypixelApi.toFixed(dungeons.avrSecrets(), 2))))
                .append(hoverText(" §8| §7Blood: §c" + watcherKills,
                        Component.literal("§7Total Watcher Kills: §c" + watcherKills + "\n§7Blood Mobs Killed: §5"
                                + HypixelApi.formatNumber(String.valueOf(bloodMobKills)))))
                .append(Component.literal("\n"));
    }

    private static MutableComponent buildClassLevelsLine(HypixelApi.DungeonsData dungeons) {
        MutableComponent line = Component.literal("§7Classes: ");
        List<HypixelApi.ClassLevel> levels = dungeons.classLevels();
        for (int index = 0; index < levels.size(); index++) {
            HypixelApi.ClassLevel level = levels.get(index);
            String colorCode = "§" + level.dungeonClass().colorCode;
            if (index > 0) line.append(Component.literal("§8/"));
            line.append(hoverText(colorCode + HypixelApi.toFixed(level.level(), 2),
                    Component.literal(colorCode + level.dungeonClass().name() + " " + colorCode + "Level\n§7XP: §b"
                            + HypixelApi.formatNumber(String.valueOf(level.xp())))));
        }
        line.append(hoverText(" §8(§7Avg: §a" + HypixelApi.toFixed(dungeons.classAverage(), 1) + "§8)",
                Component.literal("§7Class Average\n§7Total Class XP: §b" + HypixelApi.formatNumber(String.valueOf(dungeons.totalClassXp())))));
        line.append(Component.literal("\n"));
        return line;
    }

    private static MutableComponent buildFloorHover(HypixelApi.DungeonTypeData dungeonType, String title, String floorPrefix) {
        MutableComponent hover = Component.literal(title);
        for (int floor = 1; floor <= 7; floor++) {
            String key = String.valueOf(floor);
            long sPlusMs = (long) HypixelApi.num(dungeonType.fastestTimeSPlus, key);
            long bestMs = (long) HypixelApi.num(dungeonType.fastestTimes, key);
            int comps = (int) HypixelApi.num(dungeonType.tierComps, key);
            String timeStr = sPlusMs > 0 ? "§a" + HypixelApi.formatTime(sPlusMs, 2)
                    : bestMs > 0 ? "§7" + HypixelApi.formatTime(bestMs, 2) : "§8None";
            hover.append(Component.literal("\n" + floorPrefix + floor + ": " + timeStr + " §8(§b" + comps + "§8)"));
        }
        return hover;
    }

    private static MutableComponent buildFloorTimesLine(HypixelApi.DungeonsData dungeons, HypixelApi.MemberData member) {
        Integer mp = member.assumedMagicalPower();
        MutableComponent tunings = Component.literal("§bTunings");
        for (Map.Entry<String, Integer> tuning : member.currentTunings().entrySet()) {
            tunings.append(Component.literal("\n§7- §e" + capitalizeWords(tuning.getKey().replace("_", " ")) + "§7: " + tuning.getValue()));
        }
        return Component.literal("§7Floors: ")
                .append(hoverText("§6Normal", buildFloorHover(dungeons.catacombs, "§6§lNormal Floors", "§eF")))
                .append(Component.literal(" §8| "))
                .append(hoverText("§cMaster", buildFloorHover(dungeons.mastermode, "§c§lMaster Floors", "§cM")))
                .append(Component.literal(" §8| "))
                .append(hoverText("§7MP: " + (mp != null ? "§d" + mp : "§8Unknown"), tunings))
                .append(Component.literal("\n"));
    }

    private static String capitalizeWords(String text) {
        StringBuilder out = new StringBuilder();
        for (String word : text.split(" ")) {
            if (!out.isEmpty()) out.append(' ');
            if (word.isEmpty()) continue;
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1).toLowerCase(Locale.ROOT));
        }
        return out.toString();
    }

    // ---- Settings ----

    static void load(JsonObject root) {
        if (!root.has("betterPartyFinder") || !root.get("betterPartyFinder").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("betterPartyFinder");
        enabled = bool(o, "enabled", enabled);
        statsDisplay = bool(o, "statsDisplay", statsDisplay);
        sendKickLine = bool(o, "sendKickLine", sendKickLine);
        autoKickToggle = bool(o, "autoKick", autoKickToggle);
        floor = Math.max(0, Math.min(7, integer(o, "floor", floor)));
        mmToggle = bool(o, "masterMode", mmToggle);
        informKicked = bool(o, "informKicked", informKicked);
        maximumSeconds = integer(o, "minimumPb", maximumSeconds);
        secretsMin = integer(o, "minimumSecrets", secretsMin);
        magicalPowerReq = integer(o, "magicalPower", magicalPowerReq);
        apiOffKick = bool(o, "apiOffKick", apiOffKick);
        kickCache = bool(o, "kickCache", kickCache);
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("statsDisplay", statsDisplay);
        o.addProperty("sendKickLine", sendKickLine);
        o.addProperty("autoKick", autoKickToggle);
        o.addProperty("floor", floor);
        o.addProperty("masterMode", mmToggle);
        o.addProperty("informKicked", informKicked);
        o.addProperty("minimumPb", maximumSeconds);
        o.addProperty("minimumSecrets", secretsMin);
        o.addProperty("magicalPower", magicalPowerReq);
        o.addProperty("apiOffKick", apiOffKick);
        o.addProperty("kickCache", kickCache);
        root.add("betterPartyFinder", o);
    }

    private static boolean bool(JsonObject o, String key, boolean fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsBoolean() : fallback;
    }

    private static int integer(JsonObject o, String key, int fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsInt() : fallback;
    }
}
