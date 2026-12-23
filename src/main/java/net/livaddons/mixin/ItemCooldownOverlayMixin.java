package net.livaddons.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.livaddons.feature.Tweaks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiGraphicsExtractor.class)
public abstract class ItemCooldownOverlayMixin {
    @WrapWithCondition(method = "itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;itemCooldown(Lnet/minecraft/world/item/ItemStack;II)V"))
    private boolean witchaddons$hideItemCooldownOverlay(GuiGraphicsExtractor instance, ItemStack itemStack, int x, int y) {
        return !Tweaks.shouldHideItemCooldownOverlay();
    }
}
