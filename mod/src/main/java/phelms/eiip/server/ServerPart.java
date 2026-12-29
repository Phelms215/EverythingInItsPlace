package phelms.eiip.server;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import phelms.eiip.network.HelloPayload;
import phelms.eiip.network.PullPayload;
import phelms.eiip.network.PullResultPayload;
import phelms.eiip.network.PullResultPayload.Status;

/** Registers the payloads on both sides, greets clients that have the mod, and answers every player's pulls and clicks. */
public final class ServerPart {
	private static ShulkerPull pull;
	private static ShulkerOpen open;

	private ServerPart() {}

	public static void register(ServerConfig config) {
		use(config);
		PlayerChoices.register();
		PayloadTypeRegistry.clientboundPlay().register(HelloPayload.TYPE, HelloPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PullPayload.TYPE, PullPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(PullResultPayload.TYPE, PullResultPayload.CODEC);

		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> greet(listener.player));
		// Fabric calls this on the server thread.
		ServerPlayNetworking.registerGlobalReceiver(PullPayload.TYPE, (request, context) -> context.responseSender()
				.sendPacket(new PullResultPayload(request.requestId(), pull.pull(context.player(), request))));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> PlayerCommand.register(dispatcher));
	}

	/** Public for the game tests, which try several. */
	public static void use(ServerConfig config) {
		pull = new ShulkerPull(config);
		open = new ShulkerOpen(config);
	}

	public static ShulkerPull pull() {
		return pull;
	}

	public static ShulkerOpen open() {
		return open;
	}

	/** Tells a client with the mod whether its player may pull. A client without the mod never hears of it. */
	static void greet(ServerPlayer player) {
		if (hasMod(player)) {
			ServerPlayNetworking.send(player, new HelloPayload(HelloPayload.PROTOCOL, pull.access(player), pull.cooldownTicks()));
		}
	}

	/**
	 * Pulls for a pick that vanilla is about to handle. Not for a client with the mod: it asks for a
	 * pull itself, and sends vanilla's packet only when the player wants the normal game.
	 */
	public static boolean pullForVanilla(ServerPlayer player, ItemStack picked) {
		return !hasMod(player) && pull.pullForVanilla(player, picked) == Status.OK;
	}

	private static boolean hasMod(ServerPlayer player) {
		return ServerPlayNetworking.canSend(player, HelloPayload.TYPE);
	}
}
