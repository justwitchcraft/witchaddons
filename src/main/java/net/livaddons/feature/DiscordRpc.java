package net.livaddons.feature;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.livaddons.util.DiscordIpc;
import net.livaddons.util.HypixelUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shows a Discord Rich Presence with your SkyBlock location and the item you are holding. */
public final class DiscordRpc {
    /**
     * Application ID of the WitchAddons app on discord.com/developers. Its name is what Discord shows
     * as "Playing ...". Can be overridden in the module settings.
     */
    public static final String DEFAULT_APPLICATION_ID = "1582098715785560217";
    public static final String GITHUB_URL = "https://github.com/justwitchcraft/witchaddons";
    private static final String ICON_URL =
            "https://raw.githubusercontent.com/justwitchcraft/witchaddons/main/src/main/resources/assets/livaddons/icon.png";

    public static boolean enabled;
    public static boolean showLocation = true;
    public static boolean showHeldItem = true;
    public static boolean showElapsedTime = true;
    public static boolean showGithubButton = true;
    public static String applicationId = "";

    private static final Pattern TAB_AREA = Pattern.compile("^(?:Area|Dungeon): (.+)$");
    private static final long START_TIME = System.currentTimeMillis();
    private static final long MIN_UPDATE_GAP_MS = 4000;
    private static final long RECONNECT_GAP_MS = 15000;

    /** Last status, shown in the module settings. */
    public static volatile String status = "";

    private record Presence(String details, String state) {}

    private static volatile Presence wanted;
    private static int tick;
    private static Thread worker;

    private DiscordRpc() {
    }

    public static void init() {
        worker = new Thread(DiscordRpc::run, "WitchAddons Discord RPC");
        worker.setDaemon(true);
        worker.start();
    }

    /** Builds the presence on the client thread; the worker thread sends it. */
    public static void tick(Minecraft client) {
        if (++tick % 20 != 0) return;
        if (!enabled) {
            wanted = null;
            return;
        }
        try {
            wanted = build(client);
        } catch (Exception e) {
            wanted = new Presence("Playing Minecraft", null);
        }
    }

    public static String effectiveApplicationId() {
        String id = applicationId == null ? "" : applicationId.trim();
        return id.isEmpty() ? DEFAULT_APPLICATION_ID : id;
    }

    // ---------------------------------------------------------------- presence

    private static Presence build(Minecraft client) {
        if (client.level == null || client.player == null) return new Presence("In the menus", null);

        String details;
        if (isOnSkyBlock(client)) {
            details = showLocation ? skyBlockLocation(client) : "Playing SkyBlock";
        } else if (HypixelUtil.isOnHypixel()) {
            details = "On Hypixel";
        } else if (client.hasSingleplayerServer()) {
            details = "Singleplayer";
        } else {
            details = "Multiplayer";
        }

        String state = null;
        if (showHeldItem) {
            ItemStack held = client.player.getMainHandItem();
            if (held.isEmpty()) {
                state = "Holding nothing";
            } else {
                String name = clean(OldMasterstars.originalName(held).getString());
                state = name.isEmpty() ? null : "Holding " + name;
            }
        }
        return new Presence(details, state);
    }

    private static boolean isOnSkyBlock(Minecraft client) {
        if (!HypixelUtil.isOnHypixel() || client.level == null) return false;
        Objective sidebar = client.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
        if (sidebar == null) return false;
        String title = ChatFormatting.stripFormatting(sidebar.getDisplayName().getString());
        return title != null && title.toUpperCase(Locale.ROOT).contains("SKYBLOCK");
    }

    private static String skyBlockLocation(Minecraft client) {
        String area = tabArea(client);
        String spot = sidebarLocation(client);
        if (area == null && spot == null) return "Playing SkyBlock";
        if (area == null) return spot;
        if (spot == null || spot.equalsIgnoreCase(area) || spot.toLowerCase(Locale.ROOT).contains(area.toLowerCase(Locale.ROOT))) {
            return spot == null ? area : spot;
        }
        return area + " - " + spot;
    }

    /** The "Area: Hub" / "Dungeon: Catacombs" line from the tab list. */
    private static String tabArea(Minecraft client) {
        var connection = client.getConnection();
        if (connection == null) return null;
        for (PlayerInfo info : connection.getOnlinePlayers()) {
            Component display = info.getTabListDisplayName();
            if (display == null) continue;
            String line = ChatFormatting.stripFormatting(display.getString());
            if (line == null) continue;
            Matcher m = TAB_AREA.matcher(line.trim());
            if (m.matches()) {
                String area = clean(m.group(1));
                if (!area.isEmpty()) return area;
            }
        }
        return null;
    }

    /** The "⏣ Village" line from the scoreboard (ф in the Rift). */
    public static String sidebarLocation(Minecraft client) {
        return sidebarLocation(client.level.getScoreboard());
    }

    static String sidebarLocation(Scoreboard scoreboard) {
        Objective sidebar = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (sidebar == null) return null;
        for (PlayerScoreEntry entry : scoreboard.listPlayerScores(sidebar)) {
            // Same text the game draws: the team prefix and suffix apply even when the entry has its own display name.
            String line = PlayerTeam.formatNameForTeam(scoreboard.getPlayersTeam(entry.owner()), entry.ownerName()).getString();
            line = ChatFormatting.stripFormatting(line);
            if (line == null) continue;
            int at = Math.max(line.indexOf('⏣'), line.indexOf('ф'));
            if (at < 0) continue;
            String spot = clean(line.substring(at + 1));
            if (!spot.isEmpty()) return spot;
        }
        return null;
    }

    /** Drops formatting and the decorative symbols Hypixel puts in names and scoreboard lines. */
    private static String clean(String text) {
        String stripped = ChatFormatting.stripFormatting(text);
        if (stripped == null) return "";
        return stripped.replaceAll("[^\\p{L}\\p{N}\\p{P}\\p{Zs}+]", "").replaceAll("\\s+", " ").trim();
    }

    private static JsonObject toActivity(Presence p) {
        JsonObject activity = new JsonObject();
        activity.addProperty("type", 0);
        activity.addProperty("details", fit(p.details()));
        if (p.state() != null) activity.addProperty("state", fit(p.state()));
        if (showElapsedTime) {
            JsonObject timestamps = new JsonObject();
            timestamps.addProperty("start", START_TIME);
            activity.add("timestamps", timestamps);
        }
        JsonObject assets = new JsonObject();
        assets.addProperty("large_image", ICON_URL);
        assets.addProperty("large_text", "WitchAddons " + version());
        activity.add("assets", assets);
        if (showGithubButton) {
            JsonArray buttons = new JsonArray();
            JsonObject github = new JsonObject();
            github.addProperty("label", "GitHub");
            github.addProperty("url", GITHUB_URL);
            buttons.add(github);
            activity.add("buttons", buttons);
        }
        return activity;
    }

    /** Discord wants 2 to 128 characters. */
    private static String fit(String text) {
        if (text.length() > 128) text = text.substring(0, 125) + "...";
        while (text.length() < 2) text += " ";
        return text;
    }

    private static String version() {
        return FabricLoader.getInstance().getModContainer("livaddons")
                .map(c -> "v" + c.getMetadata().getVersion().getFriendlyString()).orElse("");
    }

    // ---------------------------------------------------------------- worker thread

    private static void run() {
        DiscordIpc ipc = null;
        String connectedId = null;
        Presence sent = null;
        String sentSettings = null;
        long lastSend = 0;
        long lastConnectTry = 0;
        while (true) {
            try {
                Thread.sleep(1000);
                Presence target = wanted;
                String id = effectiveApplicationId();

                if (target == null || id.isEmpty()) {
                    if (ipc != null) {
                        try {
                            ipc.setActivity(null);
                        } catch (Exception ignored) {
                        }
                        ipc.close();
                        ipc = null;
                    }
                    sent = null;
                    status = enabled && id.isEmpty() ? "§cNo Discord application ID set" : "";
                    continue;
                }

                if (ipc != null && !id.equals(connectedId)) {
                    ipc.close();
                    ipc = null;
                }
                long now = System.currentTimeMillis();
                if (ipc == null) {
                    if (now - lastConnectTry < RECONNECT_GAP_MS) continue;
                    lastConnectTry = now;
                    try {
                        ipc = DiscordIpc.connect(id);
                        connectedId = id;
                        sent = null;
                        status = "§aConnected to Discord";
                    } catch (Exception e) {
                        status = "§7Discord not found, retrying...";
                        continue;
                    }
                }

                String settings = showElapsedTime + "|" + showGithubButton;
                if (Objects.equals(target, sent) && settings.equals(sentSettings)) continue;
                if (now - lastSend < MIN_UPDATE_GAP_MS) continue;
                try {
                    ipc.setActivity(toActivity(target));
                    sent = target;
                    sentSettings = settings;
                    lastSend = now;
                    status = "§aConnected to Discord";
                } catch (Exception e) {
                    ipc.close();
                    ipc = null;
                    status = "§cDiscord: " + e.getMessage();
                }
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                System.err.println("[WitchAddons] Discord RPC error: " + e.getMessage());
            }
        }
    }

    // ---------------------------------------------------------------- config

    static void load(JsonObject root) {
        if (!root.has("discordRpc") || !root.get("discordRpc").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("discordRpc");
        enabled = bool(o, "enabled", enabled);
        showLocation = bool(o, "showLocation", showLocation);
        showHeldItem = bool(o, "showHeldItem", showHeldItem);
        showElapsedTime = bool(o, "showElapsedTime", showElapsedTime);
        showGithubButton = bool(o, "showGithubButton", showGithubButton);
        if (o.has("applicationId") && o.get("applicationId").isJsonPrimitive()) {
            applicationId = o.get("applicationId").getAsString();
        }
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("showLocation", showLocation);
        o.addProperty("showHeldItem", showHeldItem);
        o.addProperty("showElapsedTime", showElapsedTime);
        o.addProperty("showGithubButton", showGithubButton);
        o.addProperty("applicationId", applicationId);
        root.add("discordRpc", o);
    }

    private static boolean bool(JsonObject o, String key, boolean fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsBoolean() : fallback;
    }
}
