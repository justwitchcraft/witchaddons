package net.livaddons;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.livaddons.data.PlayerDataManager;
import net.livaddons.gui.LivAddonsScreen;
import net.livaddons.feature.TerminalWaypoints;
import net.livaddons.feature.WorldBoxRenderer;
import net.livaddons.feature.MelodyAlert;
import net.livaddons.feature.FeatureSettings;
import net.livaddons.feature.TerminalsHud;
import net.livaddons.feature.LavaToWater;
import net.livaddons.feature.PartyCommands;
import net.livaddons.feature.LeapAlert;
import net.livaddons.feature.DungeonMapHud;
import net.livaddons.feature.DioriteToGlass;
import net.livaddons.feature.CommandKeybinds;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class LivAddonsClient implements ClientModInitializer {

    private int tickCounter = 0;

    @Override
    public void onInitializeClient() {
        System.out.println("[WitchAddons] Initializing WitchAddons Client...");
        FeatureSettings.load();
        TerminalsHud.register();
        DungeonMapHud.register();
        WorldBoxRenderer.register();
        net.livaddons.feature.DoorHighlight.init();
        net.livaddons.feature.PartyTracker.init();
        net.livaddons.feature.TickTimers.init();
        net.livaddons.feature.BloodCamp.init();
        net.livaddons.feature.InvincibilityTimer.init();
        net.livaddons.feature.dungeon.DungeonScore.init();
        net.livaddons.feature.MapInfo.init();
        net.livaddons.feature.Ragnarock.init();
        net.livaddons.feature.UpdateChecker.init();
        net.livaddons.feature.storage.ChestStorage.init();
        net.livaddons.feature.AutoMeow.init();
        net.livaddons.feature.DiscordRpc.init();
        net.livaddons.feature.device.Devices.init();
        net.livaddons.feature.BetterPartyFinder.init();
        ClientSendMessageEvents.MODIFY_CHAT.register(PartyCommands::replaceEmotes);
        ClientSendMessageEvents.MODIFY_COMMAND.register(command -> {
            String lower = command.toLowerCase(java.util.Locale.ROOT);
            if (lower.startsWith("pc ") || lower.startsWith("p chat ") || lower.startsWith("gc ")
                    || lower.startsWith("ac ") || lower.startsWith("msg ") || lower.startsWith("w ")
                    || lower.startsWith("r ")) return PartyCommands.replaceEmotes(command);
            return command;
        });

        ScreenEvents.BEFORE_INIT.register((client, screen, scaledWidth, scaledHeight) ->
                MelodyAlert.onScreenOpened(client, screen));
        net.livaddons.feature.overlay.ContainerOverlays.register();
        net.livaddons.feature.LeapMenu.init();

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            for (String name : new String[]{"witchaddons", "wa"}) {
                dispatcher.register(ClientCommands.literal(name)
                        .executes(context -> {
                            Minecraft client = Minecraft.getInstance();
                            client.execute(() -> client.gui.setScreen(new LivAddonsScreen()));
                            return 1;
                        })
                );
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            net.livaddons.feature.terminal.TerminalGui.tick(client);
            net.livaddons.feature.storage.StorageOverlay.tick(client);
            net.livaddons.feature.DoorHighlight.tick(client);
            net.livaddons.feature.BloodCamp.tick(client);
            net.livaddons.feature.InvincibilityTimer.tick(client);
            net.livaddons.feature.dungeon.DungeonScore.tick(client);
            net.livaddons.feature.MapInfo.tick(client);
            net.livaddons.feature.BetterPartyFinder.tick(client);
            net.livaddons.feature.AutoMeow.tick(client);
            net.livaddons.feature.DiscordRpc.tick(client);
            net.livaddons.feature.ItemFinder.tick(client);
            net.livaddons.feature.storage.ChestStorage.tick(client);
            if (client.level == null || client.player == null) return;
            net.livaddons.feature.dungeon.DungeonTeam.tick(client);

            PlayerDataManager.getInstance().requestCosmeticDirectory();
            LavaToWater.tick(client);
            DioriteToGlass.tick(client);
            PartyCommands.tick(client);
            LeapAlert.tick(client);
            CommandKeybinds.tick(client);
            net.livaddons.feature.AutoSprint.tick(client);
            tickCounter++;
            if (tickCounter >= 40) {
                tickCounter = 0;

                List<UUID> visiblePlayerUuids = new ArrayList<>();

                if (client.getConnection() != null) {
                    for (net.minecraft.client.multiplayer.PlayerInfo info : client.getConnection().getOnlinePlayers()) {
                        if (info.getProfile() != null && info.getProfile().id() != null) {
                            visiblePlayerUuids.add(info.getProfile().id());
                        }
                    }
                }

                for (AbstractClientPlayer player : client.level.players()) {
                    if (!visiblePlayerUuids.contains(player.getUUID())) {
                        visiblePlayerUuids.add(player.getUUID());
                    }
                }

                if (!visiblePlayerUuids.isEmpty()) {
                    PlayerDataManager.getInstance().requestBulkFetch(visiblePlayerUuids);
                }
            }
        });
    }
}
