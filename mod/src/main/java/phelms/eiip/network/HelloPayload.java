package phelms.eiip.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The server part tells a joining client that it is there, and whether this player may pull. */
public record HelloPayload(int protocol, Access access, int cooldownTicks) implements CustomPacketPayload {
	public static final int PROTOCOL = 1;

	/** Sent by number: add new ones at the end. */
	public enum Access { ALLOWED, DISABLED, NO_PERMISSION, PLAYER_OFF }

	public static final Type<HelloPayload> TYPE = Ids.type("hello");
	private static final StreamCodec<ByteBuf, Access> ACCESS = Ids.constant(Access.values(), Access.DISABLED);
	public static final StreamCodec<ByteBuf, HelloPayload> CODEC = StreamCodec.of(HelloPayload::write, HelloPayload::read);

	private static void write(ByteBuf buffer, HelloPayload hello) {
		ByteBufCodecs.VAR_INT.encode(buffer, hello.protocol);
		ACCESS.encode(buffer, hello.access);
		ByteBufCodecs.VAR_INT.encode(buffer, hello.cooldownTicks);
	}

	/** Another protocol may go on differently, and bytes left unread would disconnect the player. */
	private static HelloPayload read(ByteBuf buffer) {
		int protocol = ByteBufCodecs.VAR_INT.decode(buffer);
		if (protocol != PROTOCOL) {
			buffer.skipBytes(buffer.readableBytes());
			return new HelloPayload(protocol, Access.DISABLED, 0);
		}
		return new HelloPayload(protocol, ACCESS.decode(buffer), ByteBufCodecs.VAR_INT.decode(buffer));
	}

	@Override
	public Type<HelloPayload> type() {
		return TYPE;
	}
}
