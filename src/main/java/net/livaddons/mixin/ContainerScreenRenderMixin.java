package net.livaddons.mixin;

import net.livaddons.feature.overlay.ContainerOverlays;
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
}
