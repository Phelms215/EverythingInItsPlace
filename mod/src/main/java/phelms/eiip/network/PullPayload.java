package phelms.eiip.network;

import com.mojang.datafixers.util.Either;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The client asks for the item of a block or an entity (by its id) to be pulled into a hotbar slot.
 * It names no box and no item: the server works those out, so nothing here has to be trusted.
 */
public record PullPayload(int requestId, Either<BlockPos, Integer> target, int targetSlot) implements CustomPacketPayload {
	public static final Type<PullPayload> TYPE = Ids.type("pull");
	public static final StreamCodec<ByteBuf, PullPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, PullPayload::requestId,
			ByteBufCodecs.either(BlockPos.STREAM_CODEC, ByteBufCodecs.VAR_INT), PullPayload::target,
			ByteBufCodecs.VAR_INT, PullPayload::targetSlot,
			PullPayload::new);

	@Override
	public Type<PullPayload> type() {
		return TYPE;
	}
}
