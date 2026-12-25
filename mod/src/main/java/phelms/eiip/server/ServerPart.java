package phelms.eiip.server;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import phelms.eiip.network.HelloPayload;
import phelms.eiip.network.PullPayload;
import phelms.eiip.network.PullResultPayload;

/** Registers the payloads on both sides, greets clients that have the mod, and answers their pulls. */
public final class ServerPart {
	private ServerPart() {}

	public static void register(ServerConfig config) {
		PayloadTypeRegistry.clientboundPlay().register(HelloPayload.TYPE, HelloPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PullPayload.TYPE, PullPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(PullResultPayload.TYPE, PullResultPayload.CODEC);

		ShulkerPull pull = new ShulkerPull(config);
		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> {
			// A client without the mod never hears of it.
			if (ServerPlayNetworking.canSend(listener, HelloPayload.TYPE)) {
				sender.sendPacket(new HelloPayload(HelloPayload.PROTOCOL, pull.access(listener.player), pull.cooldownTicks()));
			}
		});
		// Fabric calls this on the server thread.
		ServerPlayNetworking.registerGlobalReceiver(PullPayload.TYPE, (request, context) -> context.responseSender()
				.sendPacket(new PullResultPayload(request.requestId(), pull.pull(context.player(), request))));
	}
}
