package net.livaddons.feature.overlay;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.livaddons.feature.LeapMenu;
import net.livaddons.feature.storage.StorageOverlay;
import net.livaddons.feature.terminal.TerminalGui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.List;

/** Lets features replace how a container screen is drawn and handle its input. */
public final class ContainerOverlays {
    public interface Overlay {
        boolean isActive(AbstractContainerScreen<?> screen);

        void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta);

        /** Return true to consume the click. */
        default boolean mouseClicked(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
            return true;
        }

        default boolean mouseReleased(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
            return true;
        }

        default boolean mouseDragged(AbstractContainerScreen<?> screen, MouseButtonEvent event, double dx, double dy) {
            return true;
        }

        default boolean mouseScrolled(AbstractContainerScreen<?> screen, double mouseX, double mouseY, double vertical) {
            return true;
        }

        /** Return true to consume the key (escape / inventory key should usually be let through). */
        default boolean keyPressed(AbstractContainerScreen<?> screen, KeyEvent event) {
            return false;
        }

        default boolean charTyped(AbstractContainerScreen<?> screen, CharacterEvent event) {
            return false;
        }
    }

    private static final List<Overlay> OVERLAYS = List.of(TerminalGui.INSTANCE, LeapMenu.INSTANCE, StorageOverlay.INSTANCE);

    private ContainerOverlays() {}

    public static Overlay find(Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?> container)) return null;
        for (Overlay overlay : OVERLAYS) {
            try {
                if (overlay.isActive(container)) return overlay;
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    /** Called from the container screen render mixin; true cancels vanilla rendering. */
    public static boolean render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        Overlay overlay = find(screen);
        if (overlay == null) return false;
        overlay.render(screen, g, mouseX, mouseY, delta);
        return true;
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> container)) return;
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                Overlay overlay = find(container);
                return overlay == null || !overlay.mouseClicked(container, event);
            });
            ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> {
                Overlay overlay = find(container);
                return overlay == null || !overlay.mouseReleased(container, event);
            });
            ScreenMouseEvents.allowMouseDrag(screen).register((s, event, dx, dy) -> {
                Overlay overlay = find(container);
                return overlay == null || !overlay.mouseDragged(container, event, dx, dy);
            });
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, horizontal, vertical) -> {
                Overlay overlay = find(container);
                return overlay == null || !overlay.mouseScrolled(container, mx, my, vertical);
            });
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
                Overlay overlay = find(container);
                return overlay == null || !overlay.keyPressed(container, event);
            });
            ScreenKeyboardEvents.allowCharType(screen).register((s, event) -> {
                Overlay overlay = find(container);
                return overlay == null || !overlay.charTyped(container, event);
            });
        });
    }
}
