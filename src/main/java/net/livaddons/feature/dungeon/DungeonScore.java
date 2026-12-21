/*
 * Ported from Odin (https://github.com/odtheking/Odin),
 * Copyright (c) 2025, odtheking, BSD 3-Clause License.
 */
package net.livaddons.feature.dungeon;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Dungeon run stats read from the tab list, sidebar and chat, and the score they add up to. */
public final class DungeonScore {
    public enum Floor {
        E(0, 0.3f), F1(1, 0.3f), F2(2, 0.4f), F3(3, 0.5f), F4(4, 0.6f), F5(5, 0.7f), F6(6, 0.85f), F7(7, 1f),
        M1(1, 1f), M2(2, 1f), M3(3, 1f), M4(4, 1f), M5(5, 1f), M6(6, 1f), M7(7, 1f);

        public final int number;
        public final float requiredPercentage;

        Floor(int number, float requiredPercentage) {
            this.number = number;
            this.requiredPercentage = requiredPercentage;
        }
    }

    private static final Pattern PUZZLE = Pattern.compile("^(\\w+(?: \\w+)*|\\?\\?\\?): \\[([✖✔✦])] ?(?:\\((\\w+)\\))?$");
    private static final String EXPECTING_BLOOD = "[BOSS] The Watcher: You have proven yourself. You may pass.";
    private static final Pattern SECRET_PERCENT = Pattern.compile("^Secrets Found: ([\\d.]+)%$");
    private static final Pattern TIME = Pattern.compile("^Time: ((?:\\d+h ?)?(?:\\d+m ?)?\\d+s)$");
    private static final Pattern COMPLETED_ROOMS = Pattern.compile("^Completed Rooms: (\\d+)$");
    private static final Pattern CLEARED = Pattern.compile("^Cleared: (\\d+)% \\(\\d+\\)$");
    private static final Pattern SECRET_COUNT = Pattern.compile("^Secrets Found: (\\d+)$");
    private static final Pattern OPENED_ROOMS = Pattern.compile("^Opened Rooms: (\\d+)$");
    private static final Pattern FLOOR = Pattern.compile("The Catacombs \\((\\w+)\\)$");
    private static final Pattern PARTY_MESSAGE = Pattern.compile("^Party > (?:\\[[^]]+] )*(\\w{1,16}): (.+)$");
    private static final Pattern PUZZLE_COUNT = Pattern.compile("^Puzzles: \\((\\d+)\\)$");
    private static final Pattern DEATHS = Pattern.compile("^Team Deaths: (\\d+)$");
    private static final Pattern CRYPTS = Pattern.compile("^Crypts: (\\d+)$");
    private static final String PRINCE = "A Prince falls. +1 Bonus Score";
    private static final String BAT = "A Bat has been slain. +1 Bonus Score";

    // Announcing Mimic, Prince and Bat kills, as Odin's Mimic module does, keeps everyone's score right.
    public static boolean announceMimic = true;
    public static boolean announcePrince = true;
    public static boolean announceBat = true;

    public static Floor floor;
    public static boolean inBoss;
    public static int secretsFound;
    public static float secretsPercent;
    public static int crypts;
    public static int openedRooms;
    public static int completedRooms;
    public static int deaths;
    public static int percentCleared;
    public static String elapsedTime = "0s";
    public static boolean mimicKilled;
    public static boolean princeKilled;
    public static boolean batKilled;
    public static boolean bloodDone;
    public static int puzzleCount;
    public static boolean paul;
    public static int score;

    private static final Set<String> BAT_KILLERS = new HashSet<>();
    /** Puzzle name to status: '✔' done, '✖' failed, '✦' not done. */
    private static final Map<String, Character> PUZZLES = new HashMap<>();
    private static boolean expectingBloodUpdate;
    private static int tick;
    private static Object lastLevel;
    private static IntConsumer scoreListener = s -> {};

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    private DungeonScore() {
    }

    public static void onScoreUpdate(IntConsumer listener) {
        scoreListener = listener;
    }

    public static boolean inDungeon() {
        return DungeonTeam.inDungeon() || floor != null;
    }

    public static boolean inClear() {
        return inDungeon() && !inBoss;
    }

    public static boolean isFloor(int... numbers) {
        if (floor == null) return false;
        for (int number : numbers) if (floor.number == number) return true;
        return false;
    }

    public static void init() {
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            if (!overlay) onMessage(ChatFormatting.stripFormatting(message.getString()));
            return true;
        });
    }

    public static void tick(Minecraft client) {
        if (client.level != lastLevel) {
            lastLevel = client.level;
            reset();
        }
        if (client.level == null || client.player == null) return;

        boolean boss = boss(client);
        if (boss != inBoss) {
            inBoss = boss;
            updateScore();
        }
        if (++tick % 10 != 0) return;
        readSidebar(client);
        if (inDungeon()) readTabList(client);
        updateScore();
    }

    private static void reset() {
        floor = null;
        inBoss = false;
        secretsFound = 0;
        secretsPercent = 0;
        crypts = 0;
        openedRooms = 0;
        completedRooms = 0;
        deaths = 0;
        percentCleared = 0;
        elapsedTime = "0s";
        mimicKilled = false;
        princeKilled = false;
        batKilled = false;
        bloodDone = false;
        puzzleCount = 0;
        paul = false;
        BAT_KILLERS.clear();
        PUZZLES.clear();
        expectingBloodUpdate = false;
        score = 0;
    }

    private static boolean boss(Minecraft client) {
        if (floor == null) return false;
        double x = client.player.getX();
        double z = client.player.getZ();
        return switch (floor.number) {
            case 1 -> x > -71 && z > -39;
            case 2, 3, 4 -> x > -39 && z > -39;
            case 5, 6 -> x > -39 && z > -7;
            case 7 -> x > -7 && z > -7;
            default -> false;
        };
    }

    // ---------------------------------------------------------------- reading

    private static void readSidebar(Minecraft client) {
        Scoreboard scoreboard = client.level.getScoreboard();
        Objective sidebar = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (sidebar == null) return;
        for (PlayerScoreEntry entry : scoreboard.listPlayerScores(sidebar)) {
            PlayerTeam team = scoreboard.getPlayersTeam(entry.owner());
            if (team == null) continue;
            String text = strip(team.getPlayerPrefix().getString() + team.getPlayerSuffix().getString());

            Matcher floorMatch = FLOOR.matcher(text);
            if (floorMatch.find() && floor == null) {
                try {
                    floor = Floor.valueOf(floorMatch.group(1));
                    fetchPaul();
                } catch (IllegalArgumentException ignored) {
                }
            }
            Matcher cleared = CLEARED.matcher(text);
            if (cleared.find()) {
                int value = Integer.parseInt(cleared.group(1));
                if (percentCleared != value && expectingBloodUpdate) bloodDone = true;
                percentCleared = value;
            }
            Matcher time = TIME.matcher(text);
            if (time.find()) elapsedTime = time.group(1);
        }
    }

    private static void readTabList(Minecraft client) {
        var connection = client.getConnection();
        if (connection == null) return;
        for (PlayerInfo info : connection.getListedOnlinePlayers()) {
            Component display = info.getTabListDisplayName();
            if (display == null) continue;
            String entry = strip(display.getString());
            Matcher m;
            if ((m = SECRET_PERCENT.matcher(entry)).matches()) secretsPercent = Float.parseFloat(m.group(1));
            else if ((m = SECRET_COUNT.matcher(entry)).matches()) secretsFound = Integer.parseInt(m.group(1));
            else if ((m = COMPLETED_ROOMS.matcher(entry)).matches()) completedRooms = Integer.parseInt(m.group(1));
            else if ((m = OPENED_ROOMS.matcher(entry)).matches()) openedRooms = Integer.parseInt(m.group(1));
            else if ((m = PUZZLE_COUNT.matcher(entry)).matches()) puzzleCount = Integer.parseInt(m.group(1));
            else if ((m = DEATHS.matcher(entry)).matches()) deaths = Integer.parseInt(m.group(1));
            else if ((m = CRYPTS.matcher(entry)).matches()) crypts = Integer.parseInt(m.group(1));
            else if ((m = TIME.matcher(entry)).matches()) elapsedTime = m.group(1);
            else if ((m = PUZZLE.matcher(entry)).matches() && !m.group(1).equals("???")) {
                PUZZLES.put(m.group(1), m.group(2).charAt(0));
            }
        }
    }

    private static void onMessage(String message) {
        if (message == null || !inDungeon()) return;
        if (message.equals(EXPECTING_BLOOD)) expectingBloodUpdate = true;

        if (inClear()) {
            if (!princeKilled && message.equals(PRINCE)) {
                if (announcePrince) partyChat("Prince Killed!");
                princeKilled = true;
                updateScore();
                return;
            }
            if (message.equals(BAT)) {
                if (announceBat) partyChat("Bat Killed!");
                var player = Minecraft.getInstance().player;
                if (player != null) BAT_KILLERS.add(player.getName().getString());
                batKilled = true;
                updateScore();
                return;
            }
        }

        Matcher party = PARTY_MESSAGE.matcher(message);
        if (!party.matches()) return;
        switch (party.group(2).toLowerCase(Locale.ROOT)) {
            case "mimic killed", "mimic slain", "mimic killed!", "mimic dead", "mimic dead!" -> {
                if (isFloor(6, 7)) mimicKilled = true;
            }
            case "prince killed", "prince slain", "prince killed!", "prince dead", "prince dead!" -> princeKilled = true;
            case "bat killed", "bat slain", "bat killed!", "bat dead", "bat dead!" -> BAT_KILLERS.add(party.group(1));
            case "blaze done!", "blaze done", "blaze puzzle solved!" -> {
                if (PUZZLES.containsKey("Higher Or Lower")) PUZZLES.put("Higher Or Lower", '✔');
            }
            default -> {
                return;
            }
        }
        updateScore();
    }

    /** Called when an entity plays its death animation; a dying baby zombie in F6/F7 is the Mimic. */
    public static void onEntityEvent(LivingEntity entity, byte id) {
        if (id != 3 || mimicKilled || !isFloor(6, 7) || !inClear()) return;
        if (entity instanceof Zombie zombie && zombie.isBaby()) {
            if (announceMimic) partyChat("Mimic Killed!");
            mimicKilled = true;
            updateScore();
        }
    }

    private static void fetchPaul() {
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.hypixel.net/resources/skyblock/election"))
                .header("Accept", "application/json").timeout(Duration.ofSeconds(10)).GET().build();
        HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenAccept(response -> {
            try {
                JsonObject mayor = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonObject("mayor");
                if (mayor == null || !"Paul".equals(mayor.get("name").getAsString())) return;
                for (var perk : mayor.getAsJsonArray("perks")) {
                    if ("EZPZ".equals(perk.getAsJsonObject().get("name").getAsString())) {
                        Minecraft.getInstance().execute(() -> paul = true);
                    }
                }
            } catch (Exception ignored) {
            }
        });
    }

    // ---------------------------------------------------------------- score

    public static int totalSecrets() {
        return secretsFound == 0 || secretsPercent == 0f ? 0 : (int) Math.floor(100 / secretsPercent * secretsFound + 0.5);
    }

    public static int totalRooms() {
        return completedRooms == 0 || percentCleared == 0 ? 0
                : (int) Math.floor(completedRooms / (float) (percentCleared * 0.01) + 0.4);
    }

    public static int bonusScore() {
        int bonus = Math.min(crypts, 5);
        if (mimicKilled) bonus += 2;
        if (princeKilled) bonus += 1;
        bonus += BAT_KILLERS.size();
        if (paul) bonus += 10;
        return bonus;
    }

    private static int deathPenalty() {
        return Math.max(0, deaths * 2 - 1);
    }

    public static int neededSecrets() {
        if (floor == null) return 0;
        return (int) Math.ceil(totalSecrets() * floor.requiredPercentage * (40 - bonusScore() + deathPenalty()) / 40.0);
    }

    private static void updateScore() {
        int completed = completedRooms + (bloodDone ? 0 : 1) + (inBoss ? 0 : 1);
        int total = totalRooms() != 0 ? totalRooms() : 36;
        int totalSecrets = totalSecrets();

        int exploration = 0;
        if (floor != null) {
            int secretScore = totalSecrets > 0
                    ? Math.clamp((int) Math.floor(secretsFound / (totalSecrets * (double) floor.requiredPercentage) * 40.0), 0, 40)
                    : 0;
            exploration = secretScore + (int) Math.clamp(Math.floor(completed / (float) total * 60f), 0f, 60f);
        }
        int skillRooms = (int) Math.clamp(Math.floor(completed / (float) total * 80f), 0f, 80f);
        long donePuzzles = PUZZLES.values().stream().filter(status -> status == '✔').count();
        int puzzlePenalty = (int) (puzzleCount - donePuzzles) * 10;

        int newScore = exploration + Math.clamp(20 + skillRooms - puzzlePenalty - deathPenalty(), 20, 100)
                + bonusScore() + 100;
        if (newScore == score) return;
        score = newScore;
        scoreListener.accept(newScore);
    }

    private static void partyChat(String message) {
        if (!net.livaddons.feature.MapInfo.enabled) return;
        var player = Minecraft.getInstance().player;
        if (player != null) player.connection.sendCommand("pc " + message);
    }

    private static String strip(String text) {
        String clean = ChatFormatting.stripFormatting(text);
        return clean == null ? "" : clean.trim();
    }
}
