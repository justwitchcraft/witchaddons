package net.livaddons.feature;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;

import java.util.ArrayList;
import java.util.List;

public final class WorldBoxRenderer {
    private WorldBoxRenderer() {
    }

    public static void register() {
        LevelExtractionEvents.END_EXTRACTION.register(context -> {
            Minecraft client = Minecraft.getInstance();
            List<RenderBox> boxes = new ArrayList<>();
            boxes.addAll(TerminalWaypoints.collectBoxes(client));
            boxes.addAll(DungeonHighlights.collectBoxes(client));
            boxes.addAll(ThreeByThreeHighlights.collectBoxes(client));
            boxes.addAll(Etherwarp.collectBoxes(client));
            boxes.addAll(DoorHighlight.collectBoxes(client));
            boxes.addAll(net.livaddons.feature.storage.ChestStorage.collectBoxes(client));
            try (var ignored = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
                for (RenderBox box : boxes) {
                    int rgb = box.color() & 0x00FFFFFF;
                    int alpha = box.color() >>> 24;
                    if (alpha == 0) alpha = 0xFF;
                    int stroke = (alpha << 24) | rgb;
                    int fill = ((alpha * 0x48 / 0xFF) << 24) | rgb;
                    GizmoStyle style = switch (box.style()) {
                        case FILLED -> GizmoStyle.fill(fill);
                        case OUTLINE -> GizmoStyle.stroke(stroke, 2.0f);
                        case FILLED_OUTLINE -> GizmoStyle.strokeAndFill(stroke, 2.0f, fill);
                    };
                    var properties = Gizmos.cuboid(box.bounds(), style);
                    if (box.throughWalls()) properties.setAlwaysOnTop();
                }
                for (net.livaddons.feature.device.Devices.Box box : net.livaddons.feature.device.Devices.collectBoxes()) {
                    int argb = (Math.round(box.alpha() * 255f) << 24) | box.rgb();
                    GizmoStyle style = box.filled() ? GizmoStyle.fill(argb) : GizmoStyle.stroke(argb, box.lineWidth());
                    var properties = Gizmos.cuboid(box.box(), style);
                    if (box.throughWalls()) properties.setAlwaysOnTop();
                }
                MageBeam.render(client);
                BloodCamp.render(client);
                MapInfo.render();
                for (net.livaddons.feature.device.Devices.Text text : net.livaddons.feature.device.Devices.collectTexts()) {
                    Gizmos.billboardText(text.text(), text.position(), TextGizmo.Style.forColorAndCentered(text.color()));
                }
            }
        });
    }
}
