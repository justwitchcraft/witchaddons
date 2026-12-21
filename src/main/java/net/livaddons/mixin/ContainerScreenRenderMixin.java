package net.livaddons.mixin;

import net.livaddons.feature.SalvageOverlay;
import net.livaddons.feature.overlay.ContainerOverlays;
import net.minecraft.world.inventory.Slot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenRenderMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void witchaddons$replaceRender(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta,
                                           CallbackInfo ci) {
        if (ContainerOverlays.render((AbstractContainerScreen<?>) (Object) this, graphics, mouseX, mouseY, delta)) {
            ci.cancel();
        }
    }

    @Inject(method = "extractSlot", at = @At("HEAD"))
    private void witchaddons$slotBackground(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY,
                                            CallbackInfo ci) {
        SalvageOverlay.renderSlot(graphics, slot);
    }

    @Inject(method = "extractSlot", at = @At("TAIL"))
    private void witchaddons$slotOverlay(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY,
                                         CallbackInfo ci) {
        net.livaddons.feature.InvincibilityTimer.renderSlot(graphics, slot);
    }
}
