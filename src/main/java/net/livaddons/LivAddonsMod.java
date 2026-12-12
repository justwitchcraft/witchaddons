package net.livaddons;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

public class LivAddonsMod implements ModInitializer {
    public static final String MOD_ID = "livaddons";

    @Override
    public void onInitialize() {
        System.out.println("[WitchAddons] Initializing WitchAddons Fabric...");

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            for (String name : new String[]{"witchaddons", "wa"}) {
                dispatcher.register(Commands.literal(name)
                        .executes(context -> {
                            context.getSource().sendSuccess(
                                    () -> Component.literal("§aOpening WitchAddons menu..."), false);
                            return 1;
                        })
                );
            }
        });
    }
}
