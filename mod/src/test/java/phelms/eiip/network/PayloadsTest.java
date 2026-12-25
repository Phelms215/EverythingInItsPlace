package phelms.eiip.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.datafixers.util.Either;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Test;
import phelms.eiip.network.HelloPayload.Access;
import phelms.eiip.network.PullResultPayload.Status;

class PayloadsTest {
	@Test
	void everyPayloadSurvivesTheTrip() {
		for (Access access : Access.values()) {
			sameAfter(HelloPayload.CODEC, new HelloPayload(HelloPayload.PROTOCOL, access, 4));
		}
		for (Status status : Status.values()) {
			sameAfter(PullResultPayload.CODEC, new PullResultPayload(7, status));
		}
		sameAfter(PullPayload.CODEC, new PullPayload(7, Either.left(new BlockPos(-30, 64, 12)), 8));
		sameAfter(PullPayload.CODEC, new PullPayload(8, Either.right(1234), 0));
	}

	@Test
	void anotherProtocolIsReadToTheEnd() {
		ByteBuf buffer = bytes(2, 99, 1, 2, 3, 4, 5);
		assertEquals(2, HelloPayload.CODEC.decode(buffer).protocol());
		assertEquals(0, buffer.readableBytes());
	}

	@Test
	void unknownNumbersAreRefusals() {
		assertEquals(Access.DISABLED, HelloPayload.CODEC.decode(bytes(1, 99, 4)).access());
		assertEquals(Status.BAD_REQUEST, PullResultPayload.CODEC.decode(bytes(7, 99)).status());
	}

	private static ByteBuf bytes(int... values) {
		ByteBuf buffer = Unpooled.buffer();
		for (int value : values) {
			buffer.writeByte(value);
		}
		return buffer;
	}

	private static <T> void sameAfter(StreamCodec<ByteBuf, T> codec, T payload) {
		ByteBuf buffer = Unpooled.buffer();
		codec.encode(buffer, payload);
		assertEquals(payload, codec.decode(buffer));
		assertEquals(0, buffer.readableBytes());
	}
}
