package phelms.eiip.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The server's answer to one pull. */
public record PullResultPayload(int requestId, Status status) implements CustomPacketPayload {
	/** Sent by number: add new ones at the end. */
	public enum Status {
		OK, NOT_FOUND, IN_INVENTORY, NO_ROOM, SCREEN_OPEN, RATE_LIMITED, NO_PERMISSION, DISABLED, BAD_REQUEST,
		PLAYER_OFF
	}

	public static final Type<PullResultPayload> TYPE = Ids.type("pull_result");
	public static final StreamCodec<ByteBuf, PullResultPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, PullResultPayload::requestId,
			Ids.constant(Status.values(), Status.BAD_REQUEST), PullResultPayload::status,
			PullResultPayload::new);

	@Override
	public Type<PullResultPayload> type() {
		return TYPE;
	}
}
