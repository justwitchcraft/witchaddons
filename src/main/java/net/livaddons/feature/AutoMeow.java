package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Replies "meow" (or a custom message) when someone says meow in party, guild or all chat. */
public final class AutoMeow {
    public static final String DEFAULT_MESSAGE = "meow";

    public static boolean enabled;
    public static boolean partyChat = true;
    public static boolean guildChat = true;
    public static boolean allChat = true;
    public static String message = DEFAULT_MESSAGE;
    public static int cooldown = 5;

    private static final Pattern MEOW = Pattern.compile("(?i)\\bmeow\\b");
    private static final Pattern PARTY = Pattern.compile("^Party > (?:\\[[^]]+] )?(\\w{1,16}): (.+)$");
    private static final Pattern GUILD = Pattern.compile("^Guild > (?:\\[[^]]+] )?(\\w{1,16})(?: \\[[^]]+])?: (.+)$");
    private static final Pattern ALL = Pattern.compile("^(?:\\[\\d+] )?(?:[^\\w\\s\\[]+ )?(?:\\[[^]]+] )?(\\w{1,16}): (.+)$");
    private static final String[] NOT_ALL_CHAT = {"Party >", "Guild >", "Officer >", "Co-op >", "From ", "To "};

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
        else if (allChat && !isOtherChannel(text) && (m = ALL.matcher(text)).matches()) channel = "ac";
        else return;
        if (channel == null) return;

        String sender = m.group(1);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || sender.equalsIgnoreCase(mc.player.getGameProfile().name())) return;
        if (!MEOW.matcher(m.group(2)).find()) return;

        long now = System.currentTimeMillis();
        if (now - lastReplyAt < cooldown * 1000L || pendingCommand != null) return;
        lastReplyAt = now;
        String reply = message == null || message.isBlank() ? DEFAULT_MESSAGE : message.trim();
        pendingCommand = channel + " " + reply;
        pendingTicks = 10;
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
        allChat = bool(o, "allChat", allChat);
        if (o.has("message") && o.get("message").isJsonPrimitive()) message = o.get("message").getAsString();
        if (o.has("cooldown") && o.get("cooldown").isJsonPrimitive()) cooldown = Math.max(1, Math.min(60, o.get("cooldown").getAsInt()));
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("partyChat", partyChat);
        o.addProperty("guildChat", guildChat);
        o.addProperty("allChat", allChat);
        o.addProperty("message", message);
        o.addProperty("cooldown", cooldown);
        root.add("autoMeow", o);
    }

    private static boolean bool(JsonObject o, String key, boolean fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsBoolean() : fallback;
    }
}
