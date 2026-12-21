/*
 * Ported from Odin (https://github.com/odtheking/Odin),
 * Copyright (c) 2025, odtheking, BSD 3-Clause License.
 */
package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.livaddons.feature.dungeon.DungeonTeam;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Draws the Mage beam as one solid line built from the firework particles Hypixel sends for it. */
public final class MageBeam {
    public static boolean enabled;
    public static int duration = 40;
    public static int color = 0xFFAA0000;
    public static boolean depthCheck = true;
    public static boolean hideParticles = true;
    public static int minPoints = 3;
    /** 0 = invisible, 100 = solid. */
    public static int opacity = 100;

    private static final class Beam {
        final List<Vec3> points = new ArrayList<>();
        final long tick;
        final long expires;

        Beam(Vec3 first, long tick, long expires) {
            points.add(first);
            this.tick = tick;
            this.expires = expires;
        }
    }

    private static final List<Beam> BEAMS = new ArrayList<>();
    private static Object lastLevel;

    private MageBeam() {
    }

    /** Called on the main thread for every particle packet. Returns true to drop the packet. */
    public static boolean onParticle(ClientboundLevelParticlesPacket packet) {
        if (!enabled || !DungeonTeam.inDungeon() || packet.getParticle().getType() != ParticleTypes.FIREWORK) return false;

        long now = TickTimers.serverTick();
        Vec3 point = new Vec3(packet.getX(), packet.getY(), packet.getZ());
        Beam recent = BEAMS.isEmpty() ? null : BEAMS.getLast();
        if (recent != null && recent.tick == now && inBeamDirection(recent.points, point)) {
            recent.points.add(point);
        } else {
            BEAMS.add(new Beam(point, now, now + duration));
        }
        return hideParticles;
    }

    private static boolean inBeamDirection(List<Vec3> points, Vec3 point) {
        if (points.size() <= 1) return true;
        Vec3 last = points.getLast();
        return last.subtract(points.getFirst()).normalize().dot(point.subtract(last).normalize()) > 0.99;
    }

    /** Adds the beams to the current gizmo collection. */
    public static void render(Minecraft client) {
        if (client.level != lastLevel) {
            lastLevel = client.level;
            BEAMS.clear();
        }
        long now = TickTimers.serverTick();
        BEAMS.removeIf(beam -> now >= beam.expires);
        if (!enabled || BEAMS.isEmpty() || client.player == null || !DungeonTeam.inDungeon()) return;

        Vec3 player = client.player.position();
        for (Beam beam : BEAMS) {
            if (beam.points.size() < minPoints) continue;
            Vec3 closest = beam.points.getFirst();
            Vec3 furthest = closest;
            double min = closest.distanceToSqr(player);
            double max = min;
            for (Vec3 point : beam.points) {
                double dist = point.distanceToSqr(player);
                if (dist < min) {
                    min = dist;
                    closest = point;
                }
                if (dist > max) {
                    max = dist;
                    furthest = point;
                }
            }
            if (closest.equals(furthest) || opacity <= 0) continue;
            int alpha = Math.round(Math.clamp(opacity, 0, 100) * 2.55f);
            var line = Gizmos.line(closest, furthest, (alpha << 24) | (color & 0xFFFFFF), 8f);
            if (!depthCheck) line.setAlwaysOnTop();
        }
    }

    static void load(JsonObject root) {
        if (!root.has("mageBeam") || !root.get("mageBeam").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("mageBeam");
        enabled = bool(o, "enabled", enabled);
        duration = integer(o, "duration", duration);
        color = integer(o, "color", color);
        depthCheck = bool(o, "depthCheck", depthCheck);
        hideParticles = bool(o, "hideParticles", hideParticles);
        minPoints = integer(o, "minPoints", minPoints);
        opacity = Math.clamp(integer(o, "opacity", opacity), 0, 100);
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("duration", duration);
        o.addProperty("color", color);
        o.addProperty("depthCheck", depthCheck);
        o.addProperty("hideParticles", hideParticles);
        o.addProperty("minPoints", minPoints);
        o.addProperty("opacity", opacity);
        root.add("mageBeam", o);
    }

    private static boolean bool(JsonObject o, String key, boolean fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsBoolean() : fallback;
    }

    private static int integer(JsonObject o, String key, int fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsInt() : fallback;
    }
}
