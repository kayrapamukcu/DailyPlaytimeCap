package kurtisdede.dailyplaytimecap;

import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.UUID;

public class DailyPlaytimeCap implements ModInitializer {
	public static final String MOD_ID = "dailyplaytimecap";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static final SuggestionProvider<CommandSourceStack> ONLINE_PLAYER_NAMES =
			SuggestionProviders.serverOnly((server, context, builder) -> SuggestionContext.suggest(
					server.getPlayerList().getPlayers().stream().map(Player::nameAndId).map(NameAndId::name),
					builder
			));

	@Override
	public void onInitialize() {
		LOGGER.info("DailyPlaytimeCap mod initializing...");
		DPCStore.load();

		// register commands
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
					dispatcher.register(
							Commands.literal("dailyplaytime")
									.then(Commands.literal("set")
											.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_MODERATORS))
											.then(Commands.argument("player", GameProfileArgument.gameProfile())
													.suggests(ONLINE_PLAYER_NAMES)
													.then(Commands.argument("time_minutes", IntegerArgument.integer(1, 1440))
															.executes(DPCCommands::executeDailyPlaytimeSet)
													)
											)
									)
									.then(Commands.literal("check")
											.executes(DPCCommands::executeDailyPlaytimeCheck)
											.then(Commands.argument("player", GameProfileArgument.gameProfile())
													.suggests(ONLINE_PLAYER_NAMES)
													.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_MODERATORS))
													.executes(DPCCommands::executeDailyPlaytimeCheckOther)
											)
									)
									.then(Commands.literal("remove")
											.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_MODERATORS))
											.then(Commands.argument("player", GameProfileArgument.gameProfile())
													.suggests(ONLINE_PLAYER_NAMES)
													.executes(DPCCommands::executeDailyPlaytimeRemove)
											)
									)
									.then(Commands.literal("add_extra_time")
											.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_MODERATORS))
											.then(Commands.argument("player", GameProfileArgument.gameProfile())
													.suggests(ONLINE_PLAYER_NAMES)
													.then(Commands.argument("time_minutes", IntegerArgument.integer(1, 1440))
															.executes(DPCCommands::executeDailyPlaytimeAddExtraTime)
													)
											)
									)
					);
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			UUID uuid = handler.player.getUUID();
			DPCStore.resetIfNewDay();

			DPCStore.PlayerLimit limit = DPCStore.getLimit(uuid);
			if (limit != null && limit.left <= 0) {
				LocalDateTime now = LocalDateTime.now();
				int minutesLeft = 1440 - (now.getHour() * 60 + now.getMinute());
				handler.disconnect(Component.literal("You have reached your daily playtime limit. You can log in again in " + minutesLeft + " minute(s)."));
			}
		});

		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			DPCStore.save();
		});

		ServerTickEvents.END_SERVER_TICK.register(DailyPlaytimeTicker::onEndTick);
	}
}

