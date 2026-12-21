package net.livaddons.feature;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;

/** Warns in chat when joining Hypixel with an older WitchAddons than the latest GitHub release. */
public final class UpdateChecker {
    private static final String LATEST_RELEASE = "https://api.github.com/repos/justwitchcraft/witchaddons/releases/latest";
    private static final String RELEASES_PAGE = "https://github.com/justwitchcraft/witchaddons/releases/latest";
    /** Wait a few seconds after joining so the warning is not buried under the lobby messages. */
    private static final int DELAY_TICKS = 60;

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static volatile String latest;
    private static int ticksUntilWarning = -1;

    private UpdateChecker() {
    }

    public static void init() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (!isHypixel(client.getCurrentServer())) return;
            fetchLatest();
            ticksUntilWarning = DELAY_TICKS;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ticksUntilWarning = -1);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (ticksUntilWarning < 0 || client.player == null) return;
            if (ticksUntilWarning > 0) {
                ticksUntilWarning--;
                return;
            }
            String newest = latest;
            if (newest == null) return; // still fetching; check again next tick
            ticksUntilWarning = -1;
            String current = currentVersion();
            if (isOlder(current, newest)) warn(client, current, newest);
        });
    }

    /** Only mc.hypixel.net and hypixel.net, with or without a port. */
    private static boolean isHypixel(ServerData server) {
        if (server == null || server.ip == null) return false;
        String host = server.ip.trim().toLowerCase(Locale.ROOT);
        int colon = host.indexOf(':');
        if (colon >= 0) host = host.substring(0, colon);
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        return host.equals("mc.hypixel.net") || host.equals("hypixel.net");
    }

    private static void fetchLatest() {
        HttpRequest request = HttpRequest.newBuilder(URI.create(LATEST_RELEASE))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "WitchAddons")
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenAccept(response -> {
            if (response.statusCode() / 100 != 2) return;
            try {
                JsonObject release = JsonParser.parseString(response.body()).getAsJsonObject();
                latest = release.get("tag_name").getAsString().trim();
            } catch (Exception ignored) {
            }
        }).exceptionally(error -> null);
    }

    private static String currentVersion() {
        return FabricLoader.getInstance().getModContainer("livaddons")
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString())
                .orElse("0");
    }

    /** Compares the numbers in each version ("1.4.3", "v1.4.4pre"); text after them is ignored. */
    static boolean isOlder(String current, String newest) {
        int[] a = numbers(current);
        int[] b = numbers(newest);
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? a[i] : 0;
            int y = i < b.length ? b[i] : 0;
            if (x != y) return x < y;
        }
        return false;
    }

    private static int[] numbers(String version) {
        String clean = version.replaceFirst("^[vV]", "");
        String[] parts = clean.split("\\.");
        int[] result = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String digits = parts[i].replaceFirst("^(\\d*).*$", "$1");
            result[i] = digits.isEmpty() ? 0 : Integer.parseInt(digits);
        }
        return result;
    }

    private static void warn(Minecraft client, String current, String newest) {
        Component line = Component.literal("§4§m                                                            ");
        MutableComponent link = Component.literal("§a§l[CLICK TO DOWNLOAD " + newest + "]").withStyle(style -> style
                .withClickEvent(new ClickEvent.OpenUrl(URI.create(RELEASES_PAGE)))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("§7Opens " + RELEASES_PAGE))));

        client.player.sendSystemMessage(line);
        client.player.sendSystemMessage(Component.literal("§c§lWitchAddons is OUTDATED!"));
        client.player.sendSystemMessage(Component.literal("§7You are using §c" + current + "§7, the latest version is §a" + newest + "§7."));
        client.player.sendSystemMessage(Component.literal("§7Update to get the newest features and fixes. ").append(link));
        client.player.sendSystemMessage(line);
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 0.5f));
    }
}
