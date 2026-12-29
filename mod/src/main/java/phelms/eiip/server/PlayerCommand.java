package phelms.eiip.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.function.BiConsumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import phelms.eiip.network.HelloPayload.Access;

/** {@code /eiip}: each player's own switches (DESIGN.md 6.5). In English, as a client without the mod has no translations. */
final class PlayerCommand {
	private PlayerCommand() {}

	static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("eiip")
				.executes(context -> tell(context.getSource(), true, true))
				.then(onOff("pull", (player, on) -> {
					PlayerChoices.setPull(player, on);
					ServerPart.greet(player);
				}, true, false))
				.then(onOff("open", PlayerChoices::setOpen, false, true)));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> onOff(String name, BiConsumer<ServerPlayer, Boolean> set,
			boolean tellPull, boolean tellOpen) {
		LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal(name)
				.executes(context -> tell(context.getSource(), tellPull, tellOpen));
		for (boolean on : new boolean[] {true, false}) {
			command.then(Commands.literal(on ? "on" : "off").executes(context -> {
				set.accept(context.getSource().getPlayerOrException(), on);
				return tell(context.getSource(), tellPull, tellOpen);
			}));
		}
		return command;
	}

	private static int tell(CommandSourceStack source, boolean pull, boolean open) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		if (pull) {
			Access access = ServerPart.pull().serverAccess(player);
			tell(source, "Pick Block pulls from shulker boxes you carry: ", !PlayerChoices.pullOff(player), switch (access) {
				case DISABLED -> " (this server doesn't allow it)";
				case NO_PERMISSION -> " (you have no permission for it here)";
				default -> "";
			});
		}
		if (open) {
			tell(source, "Right-click opens shulker boxes in your inventory: ", !PlayerChoices.openOff(player),
					ServerPart.open().allowed() ? "" : " (this server doesn't allow it)");
		}
		return 1;
	}

	/** Never to other operators: that would show a hidden one using it. */
	private static void tell(CommandSourceStack source, String what, boolean on, String note) {
		source.sendSuccess(() -> Component.literal(what + (on ? "on" : "off") + note), false);
	}
}
