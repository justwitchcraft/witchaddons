package net.livaddons.feature.dungeon;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Dungeon teammates parsed from the tab list ("[Lvl] Name (Class Level)"). */
public final class DungeonTeam {
    private static final Pattern TAB_ENTRY =
            Pattern.compile("^\\[\\d+] (?:\\[[^]]+] )*([A-Za-z0-9_]{1,16}) .*\\((\\w+)(?: (\\w+))?\\)$");

    public enum DungeonClass {
        Archer(0xFFAA0000),
        Berserk(0xFFFFAA00),
        Healer(0xFFAA00AA),
        Mage(0xFF00AAAA),
        Tank(0xFF00AA00),
        Empty(0xFFAAAAAA);

        public final int color;

        DungeonClass(int color) {
            this.color = color;
        }

        public static DungeonClass fromName(String name) {
            for (DungeonClass value : values()) if (value.name().equalsIgnoreCase(name)) return value;
            return Empty;
        }
    }

    public static final class DungeonPlayer {
        public final String name;
        public DungeonClass clazz;
        public boolean dead;

        DungeonPlayer(String name, DungeonClass clazz, boolean dead) {
            this.name = name;
            this.clazz = clazz;
            this.dead = dead;
        }

        public PlayerSkin skin() {
            var connection = Minecraft.getInstance().getConnection();
            PlayerInfo info = connection == null ? null : connection.getPlayerInfo(name);
            return info != null ? info.getSkin() : DefaultPlayerSkin.getDefaultSkin();
        }

        public AbstractClientPlayer entity() {
            var level = Minecraft.getInstance().level;
            if (level == null) return null;
            for (AbstractClientPlayer player : level.players()) {
                if (player.getName().getString().equals(name)) return player;
            }
            return null;
        }
    }

    private static final List<DungeonPlayer> TEAM = new ArrayList<>();
    private static int tick;

    private DungeonTeam() {}

    public static void tick(Minecraft client) {
        if (++tick % 10 != 0) return;
        var connection = client.getConnection();
        if (connection == null) {
            TEAM.clear();
            return;
        }
        List<DungeonPlayer> found = new ArrayList<>();
        for (PlayerInfo info : connection.getOnlinePlayers()) {
            Component display = info.getTabListDisplayName();
            if (display == null) continue;
            String line = ChatFormatting.stripFormatting(display.getString());
            if (line == null) continue;
            Matcher matcher = TAB_ENTRY.matcher(line.trim());
            if (!matcher.matches()) continue;
            String name = matcher.group(1);
            String clazz = matcher.group(2);
            boolean dead = clazz.equalsIgnoreCase("DEAD");
            DungeonPlayer previous = find(name);
            DungeonClass resolved = dead && previous != null ? previous.clazz : DungeonClass.fromName(clazz);
            if (found.stream().noneMatch(p -> p.name.equals(name))) found.add(new DungeonPlayer(name, resolved, dead));
        }
        TEAM.clear();
        TEAM.addAll(found);
    }

    public static DungeonPlayer find(String name) {
        for (DungeonPlayer player : TEAM) if (player.name.equals(name)) return player;
        return null;
    }

    public static List<DungeonPlayer> teammates() {
        return List.copyOf(TEAM);
    }

    public static DungeonPlayer self() {
        String own = Minecraft.getInstance().getUser().getName();
        return find(own);
    }

    public static List<DungeonPlayer> teammatesNoSelf() {
        String own = Minecraft.getInstance().getUser().getName().toLowerCase(Locale.ROOT);
        return TEAM.stream().filter(p -> !p.name.toLowerCase(Locale.ROOT).equals(own)).toList();
    }

    public static boolean inDungeon() {
        return !TEAM.isEmpty();
    }
}
