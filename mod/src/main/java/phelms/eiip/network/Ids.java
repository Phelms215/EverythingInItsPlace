package phelms.eiip.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import phelms.eiip.EverythingInItsPlace;

final class Ids {
	private Ids() {}

	static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String path) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(EverythingInItsPlace.MOD_ID, path));
	}

	/** An enum constant by its number. A number nobody knows reads as the fallback. */
	static <E extends Enum<E>> StreamCodec<ByteBuf, E> constant(E[] values, E fallback) {
		return ByteBufCodecs.idMapper(id -> id >= 0 && id < values.length ? values[id] : fallback, Enum::ordinal);
	}
}
