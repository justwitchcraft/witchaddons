/*
 * Ported from Odin (https://github.com/odtheking/Odin),
 * Copyright (c) 2025, odtheking, BSD 3-Clause License.
 */
package net.livaddons.feature;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/** Hypixel SkyBlock profile lookups through Odin's API proxy. */
public final class HypixelApi {
    private static final String API_URL = "https://hypixel.odtheking.com/";
    private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
    private static final long TTL = 10 * 60 * 1000L;

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private record Cached<T>(T value, long timestamp) {}

    private static final Map<String, Cached<UuidData>> UUID_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Cached<PlayerInfo>> PLAYER_CACHE = new ConcurrentHashMap<>();

    public record UuidData(String name, String id) {}

    private HypixelApi() {
    }

    private static <T> T cached(Map<String, Cached<T>> cache, String name) {
        long now = System.currentTimeMillis();
        cache.values().removeIf(entry -> now - entry.timestamp() >= TTL);
        Cached<T> entry = cache.get(name.toLowerCase(Locale.ROOT));
        return entry == null ? null : entry.value();
    }

    /** Fetches the player's selected profile. Completes exceptionally with a readable message on failure. */
    public static CompletableFuture<PlayerInfo> getProfile(String name) {
        PlayerInfo hit = cached(PLAYER_CACHE, name);
        if (hit != null) return CompletableFuture.completedFuture(hit);
        return getUuid(name).thenCompose(uuid -> fetchJson(API_URL + "get/" + uuid.id()).thenCompose(json -> {
            JsonObject data = json.getAsJsonObject();
            if (data.has("cause") && !data.get("cause").isJsonNull())
                throw new IllegalStateException("Failed to get hypixel data: " + data.get("cause").getAsString());
            PlayerInfo info = new PlayerInfo(data, uuid.id(), uuid.name());
            MemberData member = info.memberData();
            CompletableFuture<PlayerInfo> result = CompletableFuture.completedFuture(info);
            // The profile data no longer includes total secrets, so fall back to the secrets endpoint.
            if (member != null && !member.dungeons.hasSecrets)
                result = fetchJson(API_URL + "secrets/" + uuid.id()).thenApply(s -> {
                    member.dungeons.secrets = s.getAsLong();
                    return info;
                }).exceptionally(e -> info);
            return result.thenApply(i -> {
                if (!i.profiles().isEmpty())
                    PLAYER_CACHE.put(name.toLowerCase(Locale.ROOT), new Cached<>(i, System.currentTimeMillis()));
                return i;
            });
        }));
    }

    public static CompletableFuture<UuidData> getUuid(String name) {
        UuidData hit = cached(UUID_CACHE, name);
        if (hit != null) return CompletableFuture.completedFuture(hit);
        return fetchUuid("https://mowojang.matdoes.dev/users/profiles/minecraft/" + name)
                .exceptionallyCompose(e -> fetchUuid("https://api.minecraftservices.com/minecraft/profile/lookup/name/" + name))
                .thenApply(data -> {
                    UUID_CACHE.put(name.toLowerCase(Locale.ROOT), new Cached<>(data, System.currentTimeMillis()));
                    return data;
                });
    }

    private static CompletableFuture<UuidData> fetchUuid(String url) {
        return fetchJson(url).thenApply(json -> {
            JsonObject o = json.getAsJsonObject();
            if (!o.has("id") || !o.has("name")) throw new IllegalStateException("Player not found");
            return new UuidData(o.get("name").getAsString(), o.get("id").getAsString());
        });
    }

    private static CompletableFuture<JsonElement> fetchJson(String url) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .header("Accept-Encoding", "gzip")
                .GET()
                .timeout(Duration.ofSeconds(10))
                .build();
        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray()).thenApply(response -> {
            byte[] bytes = response.body();
            try {
                if (response.headers().firstValue("Content-Encoding").orElse("").equalsIgnoreCase("gzip")) {
                    try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
                        bytes = in.readAllBytes();
                    }
                }
            } catch (Exception e) {
                throw new IllegalStateException(e.getMessage(), e);
            }
            String body = new String(bytes, StandardCharsets.UTF_8).trim();
            // Servers answer errors (e.g. "Hypixel error: rate limited") as plain text or HTML, not JSON.
            boolean looksLikeJson = body.startsWith("{") || body.startsWith("[") || body.matches("-?\\d+(\\.\\d+)?");
            if (response.statusCode() / 100 != 2 || !looksLikeJson) {
                String detail = body.isEmpty() || body.startsWith("<") ? "HTTP " + response.statusCode()
                        : body.length() > 120 ? body.substring(0, 120) + "..." : body;
                if (response.statusCode() == 429 && !body.toLowerCase(Locale.ROOT).contains("rate limit"))
                    detail = "Rate limited, try again in a moment";
                throw new IllegalStateException(detail);
            }
            return JsonParser.parseString(body);
        });
    }

    // ---- JSON helpers (missing values fall back to defaults, like Odin's Gson models) ----

    static JsonObject obj(JsonObject o, String key) {
        if (o == null) return new JsonObject();
        JsonElement e = o.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
    }

    static double num(JsonObject o, String key) {
        if (o == null) return 0;
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : 0;
    }

    static Double numOrNull(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : null;
    }

    static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    // ---- Data ----

    public static final class PlayerInfo {
        private final JsonObject profileData;
        public final String uuid;
        public final String name;
        private MemberData member;
        private boolean memberResolved;

        PlayerInfo(JsonObject profileData, String uuid, String name) {
            this.profileData = profileData;
            this.uuid = uuid;
            this.name = name;
        }

        List<JsonObject> profiles() {
            List<JsonObject> list = new ArrayList<>();
            JsonElement e = profileData.get("profiles");
            if (e != null && e.isJsonArray()) for (JsonElement p : e.getAsJsonArray()) if (p.isJsonObject()) list.add(p.getAsJsonObject());
            return list;
        }

        public MemberData memberData() {
            if (!memberResolved) {
                memberResolved = true;
                for (JsonObject profile : profiles()) {
                    JsonElement selected = profile.get("selected");
                    if (selected == null || !selected.isJsonPrimitive() || !selected.getAsBoolean()) continue;
                    JsonElement m = obj(profile, "members").get(uuid);
                    if (m != null && m.isJsonObject()) member = new MemberData(m.getAsJsonObject());
                    break;
                }
            }
            return member;
        }
    }

    private static final Pattern MP_REGEX = Pattern.compile("§7§4☠ §cRequires §5.+§c.");

    public static final class MemberData {
        private final JsonObject json;
        public final DungeonsData dungeons;
        private Integer cachedMagicalPower;

        MemberData(JsonObject json) {
            this.json = json;
            this.dungeons = new DungeonsData(obj(json, "dungeons"));
        }

        public int bloodMobKills() {
            JsonObject kills = obj(obj(json, "player_stats"), "kills");
            return (int) (num(kills, "watcher_summon_undead") + num(kills, "master_watcher_summon_undead"));
        }

        private JsonObject inventory() {
            return obj(json, "inventory");
        }

        public boolean inventoryApi() {
            return !str(obj(inventory(), "ender_chest_contents"), "data").isEmpty();
        }

        public Integer highestMagicalPower() {
            Double v = numOrNull(obj(json, "accessory_bag_storage"), "highest_magical_power");
            return v == null ? null : v.intValue();
        }

        public Integer assumedMagicalPower() {
            return inventoryApi() ? magicalPower() : highestMagicalPower();
        }

        public Map<String, Integer> currentTunings() {
            Map<String, Integer> map = new LinkedHashMap<>();
            JsonObject slot = obj(obj(obj(json, "accessory_bag_storage"), "tuning"), "slot_0");
            for (Map.Entry<String, JsonElement> e : slot.entrySet()) {
                if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber())
                    map.put(e.getKey(), e.getValue().getAsInt());
            }
            return map;
        }

        public int magicalPower() {
            if (cachedMagicalPower == null) cachedMagicalPower = calculateMagicalPower();
            return cachedMagicalPower;
        }

        private int calculateMagicalPower() {
            String data = str(obj(obj(inventory(), "bag_contents"), "talisman_bag"), "data");
            List<ItemData> talismans = itemStacks(data);
            JsonElement contacts = obj(obj(json, "nether_island_player_data"), "abiphone").get("active_contacts");
            int activeContacts = contacts != null && contacts.isJsonArray() ? contacts.getAsJsonArray().size() : 0;
            Map<String, Integer> bestPerItem = new HashMap<>();
            for (ItemData item : talismans) {
                if (item == null || item.lore().stream().anyMatch(l -> MP_REGEX.matcher(l).matches())) continue;
                int mp = item.magicalPower() + ("ABICASE".equals(item.id()) ? activeContacts / 2 : 0);
                String id = item.id().startsWith("PARTY_HAT") || item.id().startsWith("BALLOON_HAT") ? "PARTY_HAT" : item.id();
                bestPerItem.merge(id, mp, Math::max);
            }
            JsonElement prism = obj(obj(json, "rift"), "access").get("consumed_prism");
            boolean consumedPrism = prism != null && prism.isJsonPrimitive() && prism.getAsBoolean();
            return bestPerItem.values().stream().mapToInt(Integer::intValue).sum() + (consumedPrism ? 11 : 0);
        }
    }

    public enum DungeonClass {
        ARCHER('6'), BERSERK('4'), HEALER('d'), MAGE('b'), TANK('2');

        public final char colorCode;

        DungeonClass(char colorCode) {
            this.colorCode = colorCode;
        }
    }

    public record ClassLevel(DungeonClass dungeonClass, double xp, double level) {}

    public static final class DungeonsData {
        public final DungeonTypeData catacombs;
        public final DungeonTypeData mastermode;
        public long secrets;
        final boolean hasSecrets;
        private final JsonObject classes;
        private List<ClassLevel> cachedClassLevels;

        DungeonsData(JsonObject json) {
            JsonObject types = obj(json, "dungeon_types");
            this.catacombs = new DungeonTypeData(obj(types, "catacombs"));
            this.mastermode = new DungeonTypeData(obj(types, "master_catacombs"));
            this.secrets = (long) num(json, "secrets");
            this.hasSecrets = json.has("secrets");
            this.classes = obj(json, "player_classes");
        }

        public List<ClassLevel> classLevels() {
            if (cachedClassLevels == null) {
                List<ClassLevel> list = new ArrayList<>();
                for (DungeonClass c : DungeonClass.values()) {
                    double xp = num(obj(classes, c.name().toLowerCase(Locale.ROOT)), "experience");
                    list.add(new ClassLevel(c, xp, calculateDungeonLevel(xp)));
                }
                cachedClassLevels = list;
            }
            return cachedClassLevels;
        }

        public double classAverage() {
            return classLevels().stream().mapToDouble(ClassLevel::level).average().orElse(Double.NaN);
        }

        public double totalClassXp() {
            return classLevels().stream().mapToDouble(ClassLevel::xp).sum();
        }

        public int totalRuns() {
            return catacombs.completions() + mastermode.completions();
        }

        public double avrSecrets() {
            return totalRuns() > 0 ? (double) secrets / totalRuns() : 0.0;
        }
    }

    public static final class DungeonTypeData {
        public final double experience;
        public final JsonObject tierComps;
        public final JsonObject fastestTimes;
        public final JsonObject watcherKills;
        public final JsonObject fastestTimeSPlus;

        DungeonTypeData(JsonObject json) {
            this.experience = num(json, "experience");
            this.tierComps = obj(json, "tier_completions");
            this.fastestTimes = obj(json, "fastest_time");
            this.watcherKills = obj(json, "watcher_kills");
            this.fastestTimeSPlus = obj(json, "fastest_time_s_plus");
        }

        public double level() {
            return calculateDungeonLevel(experience);
        }

        public int completions() {
            int sum = 0;
            for (int i = 1; i <= 7; i++) sum += (int) num(tierComps, String.valueOf(i));
            return sum;
        }

        public int watcherKillCount() {
            double sum = 0;
            for (Map.Entry<String, JsonElement> e : watcherKills.entrySet())
                if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) sum += e.getValue().getAsDouble();
            return (int) sum;
        }
    }

    // ---- Items ----

    public record ItemData(String id, List<String> lore) {
        int magicalPower() {
            ItemRarity rarity = ItemRarity.fromLore(lore);
            if (rarity == null) return 0;
            return "HEGEMONY_ARTIFACT".equals(id) ? rarity.mp * 2 : rarity.mp;
        }
    }

    enum ItemRarity {
        COMMON("COMMON", 3), UNCOMMON("UNCOMMON", 5), RARE("RARE", 8), EPIC("EPIC", 12),
        LEGENDARY("LEGENDARY", 16), MYTHIC("MYTHIC", 22), DIVINE("DIVINE", 0),
        SPECIAL("SPECIAL", 3), VERY_SPECIAL("VERY SPECIAL", 5);

        final String loreName;
        final int mp;

        ItemRarity(String loreName, int mp) {
            this.loreName = loreName;
            this.mp = mp;
        }

        private static final Pattern RARITY_REGEX;

        static {
            StringBuilder names = new StringBuilder();
            for (ItemRarity r : values()) {
                if (!names.isEmpty()) names.append('|');
                names.append(r.loreName);
            }
            RARITY_REGEX = Pattern.compile("(" + names + ") ?([A-Z ]+)?");
        }

        static ItemRarity fromLore(List<String> lore) {
            for (int i = lore.size() - 1; i >= 0; i--) {
                var m = RARITY_REGEX.matcher(lore.get(i));
                if (!m.find()) continue;
                String rarity = m.group(1);
                for (ItemRarity r : values()) if (r.loreName.equals(rarity)) return r;
                return null;
            }
            return null;
        }
    }

    static List<ItemData> itemStacks(String data) {
        List<ItemData> list = new ArrayList<>();
        if (data.isEmpty()) return list;
        CompoundTag root;
        try {
            root = NbtIo.readCompressed(new ByteArrayInputStream(Base64.getDecoder().decode(data)), NbtAccounter.unlimitedHeap());
        } catch (Exception e) {
            return list;
        }
        ListTag items = root.getList("i").orElse(null);
        if (items == null) return list;
        for (int i = 0; i < items.size(); i++) {
            CompoundTag compound = items.getCompound(i).filter(c -> c.size() > 0).orElse(null);
            if (compound == null) { list.add(null); continue; }
            CompoundTag tag = compound.getCompound("tag").orElse(null);
            if (tag == null) { list.add(null); continue; }
            String id = tag.getCompoundOrEmpty("ExtraAttributes").getStringOr("id", "");
            CompoundTag display = tag.getCompound("display").orElse(null);
            if (display == null) { list.add(null); continue; }
            ListTag loreTag = display.getListOrEmpty("Lore");
            List<String> lore = new ArrayList<>();
            for (int j = 0; j < loreTag.size(); j++) loreTag.getString(j).ifPresent(lore::add);
            list.add(new ItemData(id, lore));
        }
        return list;
    }

    // ---- Formatting helpers ----

    private static final int[] XP_TABLE = {
            50, 75, 110, 160, 230, 330, 470, 670, 950, 1340,
            1890, 2665, 3760, 5260, 7380, 10300, 14400, 20000,
            27600, 38000, 52500, 71500, 97000, 132000, 180000,
            243000, 328000, 445000, 600000, 800000, 1065000,
            1410000, 1900000, 2500000, 3300000, 4300000, 5600000,
            7200000, 9200000, 12000000, 15000000, 19000000,
            24000000, 30000000, 38000000, 48000000, 60000000,
            75000000, 93000000, 116250000, 200000000
    };

    public static double calculateDungeonLevel(double xp) {
        if (xp <= 0) return 0.0;
        double totalXp = 0.0;
        for (int level = 0; level < XP_TABLE.length; level++) {
            int requiredXp = XP_TABLE[level];
            if (xp < totalXp + requiredXp) return level + (xp - totalXp) / requiredXp;
            totalXp += requiredXp;
        }
        return XP_TABLE.length + ((xp - totalXp) / 200000000);
    }

    public static String toFixed(double value, int decimals) {
        return String.format(Locale.US, "%." + decimals + "f", value);
    }

    public static String formatTime(long time, int decimalPlaces) {
        if (time == 0L) return "0s";
        long remaining = time;
        int hours = (int) (remaining / 3600000);
        remaining -= hours * 3600000L;
        int minutes = (int) (remaining / 60000);
        remaining -= minutes * 60000L;
        return (hours > 0 ? hours + "h " : "") + (minutes > 0 ? minutes + "m " : "")
                + toFixed(remaining / 1000f, decimalPlaces) + "s";
    }

    public static String formatNumber(String numStr) {
        double num;
        try {
            num = Double.parseDouble(numStr.replace(",", ""));
        } catch (NumberFormatException e) {
            return numStr;
        }
        if (num >= 1_000_000_000) return String.format(Locale.US, "%.2fB", num / 1_000_000_000);
        if (num >= 1_000_000) return String.format(Locale.US, "%.2fM", num / 1_000_000);
        if (num >= 1_000) return String.format(Locale.US, "%.2fK", num / 1_000);
        return String.format(Locale.US, "%.0f", num);
    }
}
