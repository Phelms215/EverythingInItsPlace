package phelms.eiip.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Slots here are 0-8, except in the builder. */
class LoadoutTest {
	@Test
	void lockingAPickSlotTakesItOutOfTheOrder() {
		Loadout locked = new Fixtures.Builder().order(7, 5, 4, 6).build().toggleLock(4, Role.HARD);
		assertEquals(Role.HARD, locked.roles().get(4));
		assertEquals(List.of(6, 3, 5), locked.pickOrder());
	}

	@Test
	void theSameLockAgainMakesTheSlotFree() {
		Loadout before = new Fixtures.Builder().build();
		Loadout after = before.toggleLock(4, Role.HARD).toggleLock(4, Role.HARD);
		assertEquals(Role.FREE, after.roles().get(4));
		assertEquals(List.of(3, 5, 6), after.pickOrder());
	}

	@Test
	void theOtherLockReplacesTheFirst() {
		Loadout soft = new Fixtures.Builder().build().toggleLock(4, Role.SOFT);
		assertEquals(Role.SOFT, soft.roles().get(4));
		assertEquals(Role.HARD, soft.toggleLock(4, Role.HARD).roles().get(4));
	}

	@Test
	void theFilterStays() {
		Loadout before = new Fixtures.Builder().filter(5, "#minecraft:stairs").build();
		assertEquals(before.filters(), before.toggleLock(4, Role.SOFT).toggleLock(4, Role.SOFT).filters());
	}

	@Test
	void aNewPickSlotGoesLast() {
		assertEquals(List.of(3, 4, 5, 6, 0), new Fixtures.Builder().build().withRole(0, Role.PICK).pickOrder());
	}

	@Test
	void movingAPickSlotSkipsTheOnesWithAFilter() {
		Loadout before = new Fixtures.Builder().filter(5, "minecraft:stone").build();
		assertEquals(List.of(3, 5, 6), before.rotation());
		assertEquals(List.of(5, 3, 6), before.movePick(5, -1).rotation());
		assertEquals(List.of(3, 6, 5), before.movePick(5, 1).rotation());
	}

	@Test
	void aPickSlotAtTheEndStays() {
		Loadout before = new Fixtures.Builder().build();
		assertEquals(before, before.movePick(3, -1));
		assertEquals(before, before.movePick(6, 1));
		assertEquals(before, before.movePick(0, 1));
	}

	@Test
	void onlyLocksCanBeToggled() {
		Loadout loadout = new Fixtures.Builder().build();
		assertThrows(IllegalArgumentException.class, () -> loadout.toggleLock(4, Role.PICK));
	}
}
