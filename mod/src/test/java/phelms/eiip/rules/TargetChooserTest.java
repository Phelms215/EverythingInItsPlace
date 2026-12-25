package phelms.eiip.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static phelms.eiip.rules.Fixtures.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import phelms.eiip.rules.Fixtures.Builder;
import phelms.eiip.rules.TargetChooser.Target;

class TargetChooserTest {
	private static final String STAIRS = "#minecraft:stairs";

	private static Optional<Target> choose(Loadout loadout, List<ItemKey> inventory, ItemKey picked, RoundRobin pointer) {
		return TargetChooser.choose(loadout, inventory.subList(0, 9), picked, pointer);
	}

	private static Optional<Target> choose(Loadout loadout, List<ItemKey> inventory, ItemKey picked) {
		return choose(loadout, inventory, picked, new RoundRobin(loadout.rotation()));
	}

	private static Optional<Target> filtered(int slot) {
		return Optional.of(new Target(slot - 1, false));
	}

	private static Optional<Target> rotated(int slot) {
		return Optional.of(new Target(slot - 1, true));
	}

	/** The design's own example: stone to 4, dirt to 5, oak stairs to 7, sand to 6. */
	@Test
	void theExampleInTheDesign() {
		Loadout loadout = new Builder().role(7, Role.FREE).filter(7, STAIRS).build();
		RoundRobin pointer = new RoundRobin(loadout.rotation());
		List<ItemKey> inventory = fullHotbar();
		inventory.set(6, null);
		List<Integer> slots = new ArrayList<>();
		for (ItemKey item : List.of(STONE, DIRT, OAK_STAIRS, SAND)) {
			Target target = choose(loadout, inventory, item, pointer).orElseThrow();
			inventory.set(target.slot(), item);
			if (target.fromRotation()) {
				pointer.advancePast(target.slot());
			}
			slots.add(target.slot() + 1);
		}
		assertEquals(List.of(4, 5, 7, 6), slots);
	}

	/** Section 4.3's table. Slot 9 has the stairs filter; 4 is where everything else goes. */
	@ParameterizedTest
	@CsvSource({
			// role, slot 9 holds, stairs go to
			"PICK, empty, 9", "PICK, stairs, 9", "PICK, other, 9",
			"FREE, empty, 9", "FREE, stairs, 9", "FREE, other, 9",
			"SOFT, empty, 9", "SOFT, stairs, 4", "SOFT, other, 4",
			"HARD, empty, 9", "HARD, stairs, 4", "HARD, other, 4"})
	void roleDecidesWhatAFilterMayPushOut(Role role, String held, int expected) {
		Loadout loadout = new Builder().role(9, role).filter(9, STAIRS).build();
		List<ItemKey> inventory = fullHotbar();
		inventory.set(8, switch (held) {
			case "empty" -> null;
			case "stairs" -> BIRCH_STAIRS;
			default -> PICKAXE;
		});
		assertEquals(expected == 9 ? filtered(9) : rotated(4), choose(loadout, inventory, OAK_STAIRS));
	}

	/** The requester's layout: everything locked except 5 (Pick) and 6 (Pick with a filter). */
	@Test
	void aFilterSlotTakesNoTurns() {
		Loadout loadout = new Builder().role(4, Role.SOFT).role(7, Role.SOFT).role(8, Role.SOFT).role(9, Role.SOFT)
				.filter(6, STAIRS).build();
		RoundRobin pointer = new RoundRobin(loadout.rotation());
		List<ItemKey> inventory = fullHotbar();
		for (ItemKey item : List.of(OAK_STAIRS, STONE, DIRT, BIRCH_STAIRS, SAND)) {
			Target target = choose(loadout, inventory, item, pointer).orElseThrow();
			assertEquals(item == OAK_STAIRS || item == BIRCH_STAIRS ? filtered(6) : rotated(5), Optional.of(target));
			inventory.set(target.slot(), item);
			if (target.fromRotation()) {
				pointer.advancePast(target.slot());
			}
		}
	}

	@ParameterizedTest
	@EnumSource(Role.class)
	void aNonMatchingItemNeverReachesAFilterSlot(Role role) {
		Loadout loadout = new Builder().role(9, role).filter(9, STAIRS).build();
		List<ItemKey> inventory = fullHotbar();
		inventory.set(8, null);
		assertEquals(rotated(4), choose(loadout, inventory, STONE));
	}

	@Test
	void aFilterKeepsItsSlotsPlaceInTheSavedPickOrder() {
		Loadout loadout = new Builder().order(5, 4, 6, 7).filter(4, STAIRS).build();
		assertEquals(List.of(4, 3, 5, 6), loadout.pickOrder());
		assertEquals(List.of(4, 5, 6), loadout.rotation());
	}

	@Test
	void severalFiltersPreferIdThenEmptyThenLowest() {
		List<ItemKey> inventory = fullHotbar();
		inventory.set(5, null);
		assertEquals(filtered(7), choose(
				new Builder().filter(5, STAIRS).filter(6, STAIRS).filter(7, "oak_stairs").build(), inventory, OAK_STAIRS));
		assertEquals(filtered(6), choose(
				new Builder().filter(5, STAIRS).filter(6, STAIRS).build(), inventory, OAK_STAIRS));
		assertEquals(filtered(4), choose(
				new Builder().filter(4, STAIRS).filter(5, STAIRS).build(), inventory, OAK_STAIRS));
	}

	@Test
	void anEmptyPickSlotIsFoundFromThePointerOnwards() {
		Loadout loadout = new Builder().build();
		RoundRobin pointer = new RoundRobin(loadout.rotation());
		pointer.advancePast(4);
		List<ItemKey> inventory = fullHotbar();
		inventory.set(3, null);
		assertEquals(rotated(4), choose(loadout, inventory, STONE, pointer));
		inventory.set(6, null);
		assertEquals(rotated(7), choose(loadout, inventory, STONE, pointer));
	}

	@Test
	void withFillEmptyFirstOffThePointerWins() {
		Loadout loadout = new Builder().emptyFirst(false).build();
		List<ItemKey> inventory = fullHotbar();
		inventory.set(4, null);
		assertEquals(rotated(4), choose(loadout, inventory, STONE));
	}

	@Test
	void emptySlotsThatAreNotPickSlotsAreNeverChosen() {
		assertEquals(Optional.empty(), choose(new Builder().noPickSlots().build(), emptyInventory(), STONE));
	}

	@Test
	void anUnknownItemUsesNoFilter() {
		Loadout loadout = new Builder().filter(9, STAIRS).build();
		assertEquals(rotated(4), choose(loadout, emptyInventory(), null));
	}

	@Test
	void theLoadoutCleansItsPickOrder() {
		// 1 is locked and 9 is Free, so both leave; 6 was missing, so it goes last.
		assertEquals(List.of(6, 3, 4, 5), new Builder().order(1, 7, 4, 7, 9, 5).build().pickOrder());
		assertEquals(List.of(3, 4, 5, 6), new Builder().order(99, -3).build().pickOrder());
		assertThrows(IllegalArgumentException.class, () -> new Loadout(true, List.of(Role.PICK), List.of(), List.of(),
				true, Loadout.Reuse.WHOLE_HOTBAR, Loadout.CreativeMode.MOD_RULES, true, Loadout.ServerSafe.OFF, false));
	}
}
