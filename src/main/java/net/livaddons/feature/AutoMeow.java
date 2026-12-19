package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Replies "meow" (or a custom message) when someone says a trigger word in party, guild, co-op or all chat. */
public final class AutoMeow {
    public static final String DEFAULT_MESSAGE = "meow";
    public static final String DEFAULT_TRIGGERS = "meow";

    public static boolean enabled;
    public static boolean partyChat = true;
    public static boolean guildChat = true;
    public static boolean coopChat = true;
    public static boolean allChat = true;
    /** Comma-separated words or phrases to reply to. */
    public static String triggers = DEFAULT_TRIGGERS;
    public static String message = DEFAULT_MESSAGE;
    public static int cooldown = 5;

    private static final Pattern PARTY = Pattern.compile("^Party > (?:\\[[^]]+] )?(\\w{1,16}): (.+)$");
    private static final Pattern GUILD = Pattern.compile("^Guild > (?:\\[[^]]+] )?(\\w{1,16})(?: \\[[^]]+])?: (.+)$");
    private static final Pattern COOP = Pattern.compile("^Co-op > (?:\\[[^]]+] )?(\\w{1,16}): (.+)$");
    private static final Pattern ALL = Pattern.compile("^(?:\\[\\d+] )?(?:[^\\w\\s\\[]+ )?(?:\\[[^]]+] )?(\\w{1,16}): (.+)$");
    private static final String[] NOT_ALL_CHAT = {"Party >", "Guild >", "Officer >", "Co-op >", "From ", "To "};

    private static String compiledTriggers;
    private static Pattern triggerPattern;
    private static long lastReplyAt;
    private static String pendingCommand;
    private static int pendingTicks;

    private AutoMeow() {
    }

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((component, overlay) -> {
            if (!overlay) onMessage(component);
        });
        ClientReceiveMessageEvents.CHAT.register((component, signed, sender, params, timestamp) -> onMessage(component));
    }

    private static void onMessage(Component component) {
        if (!enabled || component == null) return;
        String text = ChatFormatting.stripFormatting(component.getString());
        if (text == null) return;
        text = text.trim();

        String channel = null;
        Matcher m;
        if (partyChat && (m = PARTY.matcher(text)).matches()) channel = "pc";
        else if (guildChat && (m = GUILD.matcher(text)).matches()) channel = "gc";
        else if (coopChat && (m = COOP.matcher(text)).matches()) channel = "cc";
        else if (allChat && !isOtherChannel(text) && (m = ALL.matcher(text)).matches()) channel = "ac";
        else return;
        if (channel == null) return;

        String sender = m.group(1);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || sender.equalsIgnoreCase(mc.player.getGameProfile().name())) return;
        if (!triggerPattern().matcher(m.group(2)).find()) return;

        long now = System.currentTimeMillis();
        if (now - lastReplyAt < cooldown * 1000L || pendingCommand != null) return;
        lastReplyAt = now;
        String reply = message == null || message.isBlank() ? DEFAULT_MESSAGE : message.trim();
        pendingCommand = channel + " " + reply;
        pendingTicks = 10;
    }

    /** Matches any trigger as a whole word, ignoring case. Falls back to meow when none are set. */
    private static Pattern triggerPattern() {
        if (triggerPattern != null && triggers.equals(compiledTriggers)) return triggerPattern;
        String words = Arrays.stream(triggers.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .map(Pattern::quote).collect(Collectors.joining("|"));
        if (words.isEmpty()) words = DEFAULT_TRIGGERS;
        compiledTriggers = triggers;
        triggerPattern = Pattern.compile("(?<![\\p{L}\\p{N}_])(?:" + words + ")(?![\\p{L}\\p{N}_])",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        return triggerPattern;
    }

    private static boolean isOtherChannel(String text) {
        for (String prefix : NOT_ALL_CHAT) if (text.startsWith(prefix)) return true;
        return false;
    }

    public static void tick(Minecraft client) {
        if (pendingCommand == null || --pendingTicks > 0) return;
        if (client.player != null) client.player.connection.sendCommand(pendingCommand);
        pendingCommand = null;
    }

    static void load(JsonObject root) {
        if (!root.has("autoMeow") || !root.get("autoMeow").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("autoMeow");
        enabled = bool(o, "enabled", enabled);
        partyChat = bool(o, "partyChat", partyChat);
        guildChat = bool(o, "guildChat", guildChat);
        coopChat = bool(o, "coopChat", coopChat);
        allChat = bool(o, "allChat", allChat);
        if (o.has("triggers") && o.get("triggers").isJsonPrimitive()) triggers = o.get("triggers").getAsString();
        if (o.has("message") && o.get("message").isJsonPrimitive()) message = o.get("message").getAsString();
        if (o.has("cooldown") && o.get("cooldown").isJsonPrimitive()) cooldown = Math.max(1, Math.min(60, o.get("cooldown").getAsInt()));
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("partyChat", partyChat);
        o.addProperty("guildChat", guildChat);
        o.addProperty("coopChat", coopChat);
        o.addProperty("allChat", allChat);
        o.addProperty("triggers", triggers);
        o.addProperty("message", message);
        o.addProperty("cooldown", cooldown);
        root.add("autoMeow", o);
    }

    private static boolean bool(JsonObject o, String key, boolean fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsBoolean() : fallback;
    }
}
