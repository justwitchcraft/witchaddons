package net.livaddons.feature;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.phys.Vec3;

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
            boxes.addAll(DeviceSolver.getRenderBoxes());
            boxes.addAll(DungeonHighlights.collectBoxes(client));
            boxes.addAll(ThreeByThreeHighlights.collectBoxes(client));
            boxes.addAll(Etherwarp.collectBoxes(client));
            boxes.addAll(DoorHighlight.collectBoxes(client));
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
                for (RenderLabel label : DeviceSolver.getRenderLabels()) {
                    Vec3 position = Vec3.atCenterOf(label.position());
                    Gizmos.billboardText(label.text(), position,
                            TextGizmo.Style.forColorAndCentered(label.color()).withScale(1.2f));
                }
            }
        });
    }
}
