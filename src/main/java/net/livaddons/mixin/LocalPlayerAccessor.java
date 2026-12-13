package net.livaddons.mixin;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Last position the client sent to the server. */
@Mixin(LocalPlayer.class)
public interface LocalPlayerAccessor {
    @Accessor("xLast")
    double livaddons$getXLast();

    @Accessor("yLast")
    double livaddons$getYLast();

    @Accessor("zLast")
    double livaddons$getZLast();
}
