package net.livaddons.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.livaddons.feature.Animations;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Shadow private ItemStack mainHandItem;

    @Shadow private float oMainHandHeight;
    @Shadow private float mainHandHeight;

    @Shadow private float oOffHandHeight;
    @Shadow private float offHandHeight;

    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
    private void witchaddons$onBeforeRenderItem(AbstractClientPlayer player, float f, float g, InteractionHand hand,
                                                float attack, ItemStack itemStack, float inverseArmHeight,
                                                PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
                                                int lightCoords, CallbackInfo ci) {
        if (!Animations.enabled) return;
        if (itemStack.isEmpty()) return;

        float sign = hand == InteractionHand.MAIN_HAND ? 1.0f : -1.0f;
        poseStack.translate((float) Animations.x * sign, (float) Animations.y, (float) Animations.z);
    }

    @ModifyVariable(method = "submitArmWithItem", at = @At("HEAD"), ordinal = 2, argsOnly = true)
    private float witchaddons$modifySwingProgress(float attack) {
        if (!Animations.enabled) return attack;
        if (Animations.disableSwingAnimation) {
            boolean isTerminator = Animations.isTerminator(mainHandItem);
            if (Animations.terminatorOnly) {
                if (isTerminator) return 1f;
            } else {
                return 1f;
            }
        }
        return attack;
    }

    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
    private void witchaddons$onRenderItem(AbstractClientPlayer player, float frameInterp, float xRot, InteractionHand hand,
                                          float attack, ItemStack itemStack, float inverseArmHeight,
                                          PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
                                          int lightCoords, CallbackInfo ci) {
        if (!Animations.enabled) return;

        float s = 1.0f + (float) Animations.itemScale;
        poseStack.mulPose(Axis.XP.rotationDegrees((float) Animations.rotationX));
        poseStack.mulPose(Axis.YP.rotationDegrees((float) Animations.rotationY));
        poseStack.mulPose(Axis.ZP.rotationDegrees((float) Animations.rotationZ));
        poseStack.scale(s, s, s);
    }

    @WrapOperation(method = "swingArm", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
    private void witchaddons$onSwingArmTranslate(PoseStack instance, float xo, float yo, float zo, Operation<Void> original) {
        if (!Animations.enabled) {
            original.call(instance, xo, yo, zo);
            return;
        }
        instance.translate(xo * (float) Animations.swingX, yo * (float) Animations.swingY, zo * (float) Animations.swingZ);
    }

    @Inject(method = "shouldInstantlyReplaceVisibleItem", at = @At("HEAD"), cancellable = true)
    private void witchaddons$onShouldSkipAnimation(ItemStack currentlyVisibleItem, ItemStack expectedItem,
                                                   CallbackInfoReturnable<Boolean> cir) {
        if (Animations.enabled && Animations.disableEquip) cir.setReturnValue(true);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void witchaddons$onUpdateHeldItems(CallbackInfo ci) {
        if (Animations.enabled && Animations.disableEquip) {
            oMainHandHeight = 1f;
            mainHandHeight = 1f;
            oOffHandHeight = 1f;
            offHandHeight = 1f;
        }
    }

    @WrapWithCondition(method = "submitHandsWithItems", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionfc;)V"))
    private boolean witchaddons$disableHandMove(PoseStack instance, Quaternionfc by) {
        return !(Animations.enabled && Animations.disableHandMove);
    }
}
