package phelms.eiip.client;

import java.lang.ref.WeakReference;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import phelms.eiip.network.HelloPayload;
import phelms.eiip.network.HelloPayload.Access;
import phelms.eiip.network.PullPayload;
import phelms.eiip.network.PullResultPayload;

/** What the server the player is on said about shulker pull (DESIGN.md 6.1). */
public final class ServerSupport {
	public enum State { NOT_CONNECTED, NOT_INSTALLED, OTHER_VERSION, ALLOWED, DISABLED, NO_PERMISSION, PLAYER_OFF }

	/** The connection the hello came from. One from a server the player has left doesn't count. */
	private static WeakReference<ClientPacketListener> greeted = new WeakReference<>(null);
	private static HelloPayload hello;

	private ServerSupport() {}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(HelloPayload.TYPE, (payload, context) -> {
			greeted = new WeakReference<>(context.player().connection);
			hello = payload;
		});
		ClientPlayNetworking.registerGlobalReceiver(PullResultPayload.TYPE, (result, context) -> {
			switch (result.status()) {
				case DISABLED -> refused(Access.DISABLED);
				case NO_PERMISSION -> refused(Access.NO_PERMISSION);
				case PLAYER_OFF -> refused(Access.PLAYER_OFF);
				default -> { }
			}
			EverythingInItsPlaceClient.picks().pullAnswered(result);
		});
	}

	/** The pull was switched off, or its permission taken away, since the hello. */
	private static void refused(Access access) {
		if (hello != null) {
			hello = new HelloPayload(hello.protocol(), access, hello.cooldownTicks());
		}
	}

	/** Never true for a server without the server part, so it never gets a payload it doesn't know. */
	public static boolean canPull() {
		return state() == State.ALLOWED && ClientPlayNetworking.canSend(PullPayload.TYPE);
	}

	public static State state() {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		if (connection == null) {
			return State.NOT_CONNECTED;
		}
		if (connection != greeted.get()) {
			return State.NOT_INSTALLED;
		}
		if (hello.protocol() != HelloPayload.PROTOCOL) {
			return State.OTHER_VERSION;
		}
		return switch (hello.access()) {
			case ALLOWED -> State.ALLOWED;
			case DISABLED -> State.DISABLED;
			case NO_PERMISSION -> State.NO_PERMISSION;
			case PLAYER_OFF -> State.PLAYER_OFF;
		};
	}
}
