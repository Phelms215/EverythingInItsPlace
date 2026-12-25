package phelms.eiip.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static phelms.eiip.rules.Fixtures.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import phelms.eiip.rules.ClickGuard.Click;
import phelms.eiip.rules.ClickGuard.Input;
import phelms.eiip.rules.Fixtures.Builder;

/** Slot 2 holds the pickaxe. Clicks land on slot 2, slot 5 or a slot outside the hotbar (0). */
class ClickGuardTest {
	private static final int OFFHAND = 40;
	private final List<ItemKey> hotbar = fullHotbar().subList(0, 9);

	private boolean allows(Role role, Input input, int slot, int button, ItemKey cursor, boolean room) {
		hotbar.set(1, PICKAXE);
		return ClickGuard.allows(new Builder().role(2, role).build().roles(), hotbar,
				new Click(input, slot - 1, button, cursor, room));
	}

	private static ItemKey cursor(String name) {
		return switch (name) {
			case "same" -> PICKAXE;
			case "other" -> STONE;
			default -> null;
		};
	}

	@ParameterizedTest
	@CsvSource({
			// input, clicked slot, button, cursor, room, allowed when slot 2 is hard-locked
			"PICKUP, 2, 0, none, true, false", "PICKUP, 2, 1, none, true, false",
			"PICKUP, 2, 0, other, true, false", "PICKUP, 2, 0, same, true, true",
			"PICKUP, 2, 1, same, true, true", "PICKUP, 2, 0, same, false, false",
			"PICKUP, 5, 0, none, true, true", "PICKUP, 0, 0, other, true, true",
			"QUICK_MOVE, 2, 0, none, true, false", "QUICK_MOVE, 5, 0, none, true, true",
			"QUICK_MOVE, 0, 0, none, true, true",
			"THROW, 2, 0, none, true, false", "THROW, 2, 1, none, true, false", "THROW, 5, 0, none, true, true",
			"SWAP, 2, 4, none, true, false", "SWAP, 2, 40, none, true, false",
			"SWAP, 0, 1, none, true, false", "SWAP, 5, 1, none, true, false",
			"SWAP, 0, 4, none, true, true", "SWAP, 5, 40, none, true, true",
			"PICKUP_ALL, 0, 0, same, true, false", "PICKUP_ALL, 5, 0, same, true, false",
			"PICKUP_ALL, 0, 0, other, true, true", "PICKUP_ALL, 0, 0, none, true, true",
			"QUICK_CRAFT, 2, 0, same, true, true", "CLONE, 2, 2, none, true, true"})
	void hardLockTable(Input input, int slot, int button, String cursor, boolean room, boolean allowed) {
		assertEquals(allowed, allows(Role.HARD, input, slot, button, cursor(cursor), room));
	}

	@ParameterizedTest
	@EnumSource(names = "HARD", mode = EnumSource.Mode.EXCLUDE)
	void otherRolesBlockNothing(Role role) {
		for (Input input : Input.values()) {
			assertTrue(allows(role, input, 2, 1, STONE, true), input.toString());
			assertTrue(allows(role, input, 2, OFFHAND, null, true), input.toString());
		}
	}

	/** The mod's own refill of an empty locked slot is a SWAP, and the player may fill it too. */
	@Test
	void anEmptyHardLockedSlotCanBeFilled() {
		List<Role> roles = new Builder().role(2, Role.HARD).build().roles();
		hotbar.set(1, null);
		for (Input input : Input.values()) {
			assertTrue(ClickGuard.allows(roles, hotbar, new Click(input, 1, 4, STONE, true)), input.toString());
		}
		assertTrue(ClickGuard.allows(roles, hotbar, new Click(Input.SWAP, -1, 1, null, true)));
	}

	@Test
	void dropAndOffhandSwapAreBlockedOnlyOnAFullHardLockedSlot() {
		List<Role> roles = new Builder().role(2, Role.HARD).build().roles();
		assertTrue(ClickGuard.protects(roles, hotbar, 1));
		assertFalse(ClickGuard.protects(roles, hotbar, 0), "soft lock");
		assertFalse(ClickGuard.protects(roles, hotbar, 4), "pick slot");
		hotbar.set(1, null);
		assertFalse(ClickGuard.protects(roles, hotbar, 1), "empty");
	}
}
