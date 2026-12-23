package net.livaddons.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.livaddons.feature.Tweaks;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.special.PlayerHeadSpecialRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemStackRenderState.class)
public abstract class ItemStackRenderStateMixin {
    @Shadow ItemDisplayContext displayContext;
    @Shadow private int activeLayerCount;
    @Shadow private ItemStackRenderState.LayerRenderState[] layers;

    @Inject(method = "submit", at = @At("HEAD"))
    private void witchaddons$applyLegacyHeldSkull(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords,
                                                 int overlayCoords, int outlineColor, CallbackInfo ci) {
        if (!witchaddons$isLegacyHeldSkull()) return;
        poseStack.pushPose();
        Tweaks.transformHead(poseStack, displayContext.leftHand());
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private void witchaddons$popLegacyHeldSkull(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords,
                                                 int overlayCoords, int outlineColor, CallbackInfo ci) {
        if (!witchaddons$isLegacyHeldSkull()) return;
        poseStack.popPose();
    }

    @Unique
    private boolean witchaddons$isLegacyHeldSkull() {
        if (!Tweaks.enabled || !Tweaks.legacyHeldSkull || !displayContext.firstPerson()) return false;

        for (int i = 0; i < activeLayerCount; i++) {
            if (((ItemLayerRenderStateAccessor) layers[i]).witchaddons$getSpecialRenderer()
                    instanceof PlayerHeadSpecialRenderer) return true;
        }
        return false;
    }
}
