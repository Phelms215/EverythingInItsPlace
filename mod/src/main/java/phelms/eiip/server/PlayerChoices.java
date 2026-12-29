package phelms.eiip.server;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import phelms.eiip.EverythingInItsPlace;

/** What a player turned off for themselves. Saved with the player, and kept after dying. */
final class PlayerChoices {
	private static final AttachmentType<Boolean> PULL_OFF = type("pull_off");
	private static final AttachmentType<Boolean> OPEN_OFF = type("open_off");

	private PlayerChoices() {}

	private static AttachmentType<Boolean> type(String name) {
		return AttachmentRegistry.create(Identifier.fromNamespaceAndPath(EverythingInItsPlace.MOD_ID, name),
				builder -> builder.persistent(Codec.BOOL).copyOnDeath());
	}

	/** Makes the types known before the first player is loaded: one that isn't known then is dropped. */
	static void register() {}

	static boolean pullOff(ServerPlayer player) {
		return player.getAttachedOrElse(PULL_OFF, false);
	}

	static boolean openOff(ServerPlayer player) {
		return player.getAttachedOrElse(OPEN_OFF, false);
	}

	static void setPull(ServerPlayer player, boolean on) {
		set(player, PULL_OFF, on);
	}

	static void setOpen(ServerPlayer player, boolean on) {
		set(player, OPEN_OFF, on);
	}

	private static void set(ServerPlayer player, AttachmentType<Boolean> type, boolean on) {
		if (on) {
			player.removeAttached(type);
		} else {
			player.setAttached(type, true);
		}
	}
}
