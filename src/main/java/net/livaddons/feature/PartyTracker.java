/*
 * Ported from Odin (https://github.com/odtheking/Odin),
 * Copyright (c) 2025, odtheking, BSD 3-Clause License.
 */
package net.livaddons.feature;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tracks party members and the party leader from chat messages. */
public final class PartyTracker {
    private static final Pattern JOINED_SELF = Pattern.compile("^You have joined ((?:\\[[^]]*?])? ?)?(\\w{1,16})'s? party!$");
    private static final Pattern JOINED_OTHER = Pattern.compile("^((?:\\[[^]]*?])? ?)?(\\w{1,16}) joined the party\\.$");
    private static final Pattern LEFT_PARTY = Pattern.compile("^((?:\\[[^]]*?])? ?)?(\\w{1,16}) has left the party\\.$");
    private static final Pattern KICKED_PARTY = Pattern.compile("^((?:\\[[^]]*?])? ?)?(\\w{1,16}) has been removed from the party\\.$");
    private static final Pattern KICKED_OFFLINE = Pattern.compile("^Kicked ((?:\\[[^]]*?])? ?)?(\\w{1,16}) because they were offline\\.$");
    private static final Pattern KICKED_DISCONNECTED = Pattern.compile("^((?:\\[[^]]*?])? ?)?(\\w{1,16}) was removed from your party because they disconnected\\.$");
    private static final Pattern TRANSFER_LEAVE = Pattern.compile("^The party was transferred to ((?:\\[[^]]*?])? ?)?(\\w{1,16}) because ((?:\\[[^]]*?])? ?)?(\\w{1,16}) left$");
    private static final Pattern TRANSFER_BY = Pattern.compile("^The party was transferred to ((?:\\[[^]]*?])? ?)?(\\w{1,16}) by ((?:\\[[^]]*?])? ?)?(\\w{1,16})$");
    private static final Pattern PARTY_CHAT = Pattern.compile("^Party > ((?:\\[[^]]*?])? ?)?(\\w{1,16}): (.+)$");
    private static final Pattern PARTY_INVITE = Pattern.compile("^((?:\\[[^]]*?])? ?)?(\\w{1,16}) invited ((?:\\[[^]]*?])? ?)?(\\w{1,16}) to the party! They have 60 seconds to accept.$");
    private static final Pattern LEADER_DISCONNECTED = Pattern.compile("^The party leader, ((?:\\[[^]]*?])? ?)?(\\w{1,16}) has disconnected, they have 5 minutes to rejoin before the party is disbanded\\.$");
    private static final Pattern LEADER_REJOINED = Pattern.compile("^The party leader ((?:\\[[^]]*?])? ?)?(\\w{1,16}) has rejoined\\.$");
    private static final Pattern MEMBER_FORMAT = Pattern.compile("^((?:\\[[^]]*?])? ?)?(\\w{1,16})$");
    private static final Pattern PARTY_WITH = Pattern.compile("^You'll be partying with: (.+)$");

    private static final Pattern QUEUED_IN_FINDER = Pattern.compile("^Party Finder > Your party has been queued in the dungeon finder!$");
    private static final Pattern DUNGEON_JOIN = Pattern.compile("^Party Finder > (\\w{1,16}) joined the dungeon group! \\((\\w+) Level (\\d+)\\)$");
    private static final Pattern KUUDRA_JOIN = Pattern.compile("^Party Finder > ((?:\\[[^]]*?])? ?)?(\\w{1,16}) joined the group! \\(Combat Level (\\d+)\\)$");
    private static final Pattern MEMBERS_LIST = Pattern.compile("^Party (Leader|Moderators|Members): (.+)$");

    private static final List<Pattern> DISBAND_PATTERNS = List.of(
            Pattern.compile("^((?:\\[[^]]*?])? ?)?(\\w{1,16}) has disbanded the party!$"),
            Pattern.compile("^You have been kicked from the party by ((?:\\[[^]]*?])? ?)?(\\w{1,16})$"),
            Pattern.compile("^The party was disbanded because all invites expired and the party was empty.$"),
            Pattern.compile("^The party was disbanded because the party leader disconnected.$"),
            Pattern.compile("^You left the party.$"),
            Pattern.compile("^You are not currently in a party.$")
    );

    public static final List<String> MEMBERS = new ArrayList<>();
    private static String partyLeader;
    private static boolean inParty;

    private PartyTracker() {
    }

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            String text = ChatFormatting.stripFormatting(message.getString());
            if (text != null) onMessage(text);
        });
    }

    private static Matcher find(Pattern pattern, String message) {
        Matcher m = pattern.matcher(message);
        return m.find() ? m : null;
    }

    private static String selfName() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? null : mc.player.getGameProfile().name();
    }

    private static void onMessage(String message) {
        Matcher m;
        if ((m = find(JOINED_OTHER, message)) != null) { addMember(m.group(2)); return; }

        if ((m = find(JOINED_SELF, message)) != null) {
            addMember(m.group(2));
            partyLeader = m.group(2);
            String self = selfName();
            if (self != null) addMember(self);
            return;
        }

        if ((m = find(LEFT_PARTY, message)) != null) { removeMember(m.group(2)); return; }
        if ((m = find(KICKED_PARTY, message)) != null) { removeMember(m.group(2)); return; }
        if ((m = find(KICKED_OFFLINE, message)) != null) { removeMember(m.group(2)); return; }
        if ((m = find(KICKED_DISCONNECTED, message)) != null) { removeMember(m.group(2)); return; }

        if ((m = find(TRANSFER_BY, message)) != null) {
            addMember(m.group(2));
            addMember(m.group(4));
            partyLeader = m.group(2);
            return;
        }

        if ((m = find(TRANSFER_LEAVE, message)) != null) {
            addMember(m.group(2));
            partyLeader = m.group(2);
            removeMember(m.group(4));
            return;
        }

        if ((m = find(LEADER_DISCONNECTED, message)) != null) { partyLeader = m.group(2); return; }
        if ((m = find(LEADER_REJOINED, message)) != null) { partyLeader = m.group(2); return; }
        if ((m = find(PARTY_CHAT, message)) != null) { addMember(m.group(2)); return; }

        if ((m = find(PARTY_INVITE, message)) != null) {
            addMember(m.group(2));
            if (partyLeader == null) partyLeader = m.group(2);
            return;
        }

        if (find(QUEUED_IN_FINDER, message) != null) {
            String self = selfName();
            if (self == null) return;
            addMember(self);
            if (partyLeader == null) partyLeader = self;
            return;
        }

        for (Pattern pattern : DISBAND_PATTERNS) {
            if (pattern.matcher(message).find()) { disband(); return; }
        }

        if ((m = find(MEMBERS_LIST, message)) != null) {
            String type = m.group(1);
            for (String segment : m.group(2).split(" ●")) {
                Matcher member = find(MEMBER_FORMAT, segment.trim());
                if (member == null) continue;
                addMember(member.group(2));
                if (type.equals("Leader")) partyLeader = member.group(2);
                return;
            }
        }

        if ((m = find(PARTY_WITH, message)) != null) {
            for (String playerName : m.group(1).split(", ")) {
                Matcher member = find(MEMBER_FORMAT, playerName.trim());
                if (member != null) addMember(member.group(2));
            }
            return;
        }

        if ((m = find(KUUDRA_JOIN, message)) != null) { addMember(m.group(2)); return; }
        if ((m = find(DUNGEON_JOIN, message)) != null) addMember(m.group(1));
    }

    private static void addMember(String playerName) {
        if (!inParty) inParty = true;
        if (!MEMBERS.contains(playerName)) MEMBERS.add(playerName);
    }

    private static void removeMember(String playerName) {
        if (!MEMBERS.contains(playerName)) return;
        MEMBERS.remove(playerName);
        if (MEMBERS.isEmpty()) disband();
    }

    private static void disband() {
        MEMBERS.clear();
        partyLeader = null;
        inParty = false;
    }

    public static boolean isInParty() {
        return inParty;
    }

    public static String partyLeader() {
        return partyLeader;
    }

    public static boolean isLeader() {
        String self = selfName();
        return partyLeader != null && partyLeader.equals(self);
    }
}
