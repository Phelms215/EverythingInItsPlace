package phelms.eiip.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class RoundRobinTest {
	private final RoundRobin pointer = new RoundRobin(List.of(3, 4, 5));

	@Test
	void movesPastTheFilledSlotAndWraps() {
		assertEquals(List.of(3, 4, 5), pointer.fromPointer());
		pointer.advancePast(3);
		assertEquals(List.of(4, 5, 3), pointer.fromPointer());
		pointer.advancePast(5);
		assertEquals(List.of(3, 4, 5), pointer.fromPointer());
	}

	@Test
	void aSlotOutsideTheOrderLeavesThePointerAlone() {
		pointer.advancePast(3);
		pointer.advancePast(8);
		assertEquals(List.of(4, 5, 3), pointer.fromPointer());
	}

	@Test
	void resetStartsOverWithoutTheRemovedSlot() {
		pointer.advancePast(3);
		pointer.reset(List.of(5, 3));
		assertEquals(List.of(5, 3), pointer.fromPointer());
	}

	@Test
	void anEmptyOrderIsFine() {
		pointer.reset(List.of());
		pointer.advancePast(3);
		assertEquals(List.of(), pointer.fromPointer());
	}
}
