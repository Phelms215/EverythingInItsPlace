package phelms.eiip.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static phelms.eiip.rules.Fixtures.*;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import phelms.eiip.rules.Fixtures.Builder;
import phelms.eiip.rules.Fixtures.Item;
import phelms.eiip.rules.Loadout.CreativeMode;
import phelms.eiip.rules.Loadout.Reuse;
import phelms.eiip.rules.Loadout.ServerSafe;
import phelms.eiip.rules.PickPlanner.GameMode;
import phelms.eiip.rules.PickPlanner.Pull;
import phelms.eiip.rules.PickPlanner.Request;
import phelms.eiip.rules.TargetChooser.Target;

class PickPlannerTest {
	private static final PickPlan NOTHING = new PickPlan.Nothing();
	private static final PickPlan VANILLA = new PickPlan.Vanilla();

	/** The selected slot, 1 on screen. */
	private static final int HAND = 0;

	private final List<ItemKey> inventory = fullHotbar();

	private PickPlan survival(Builder loadout, ItemKey picked) {
		return plan(loadout, new Request(GameMode.SURVIVAL_OR_ADVENTURE, inventory, HAND, picked, false, false, Pull.NO));
	}

	private PickPlan survivalWithPull(Builder loadout, ItemKey picked) {
		return plan(loadout, new Request(GameMode.SURVIVAL_OR_ADVENTURE, inventory, HAND, picked, false, false, Pull.YES));
	}

	private PickPlan survivalWithoutServerPart(Builder loadout, ItemKey picked) {
		return plan(loadout, new Request(GameMode.SURVIVAL_OR_ADVENTURE, inventory, HAND, picked, false, false,
				Pull.SERVER_LACKS_MOD));
	}

	private PickPlan creative(Builder loadout, ItemKey picked, boolean copyData) {
		return plan(loadout, new Request(GameMode.CREATIVE, inventory, HAND, picked, copyData, false, Pull.YES));
	}

	private static PickPlan plan(Builder builder, Request request) {
		Loadout loadout = builder.build();
		return PickPlanner.plan(loadout, request, new RoundRobin(loadout.rotation()));
	}

	private static PickPlan select(int slot) {
		return new PickPlan.Select(slot - 1);
	}

	private static Target slot4() {
		return new Target(3, true);
	}

	// Who handles the press

	@Test
	void vanillaHandlesSpectatorDisabledAndVanillaCreative() {
		Request spectator = new Request(GameMode.SPECTATOR, inventory, HAND, STONE, false, false, Pull.NO);
		assertEquals(VANILLA, plan(new Builder(), spectator));
		assertEquals(VANILLA, survival(new Builder().disabled(), STONE));
		assertEquals(VANILLA, creative(new Builder().creative(CreativeMode.VANILLA), STONE, false));
		assertEquals(VANILLA, creative(new Builder().creative(CreativeMode.VANILLA), STONE, true));
	}

	@Test
	void theCreativeSettingDoesNotTouchSurvival() {
		inventory.set(20, STONE);
		assertEquals(new PickPlan.SwapFromInventory(20, slot4()),
				survival(new Builder().creative(CreativeMode.VANILLA), STONE));
	}

	// Already in the player's hand

	/** The requester's answer to 17.3: the end result would be the same, so nothing moves. */
	@Test
	void anItemInTheHandMakesAPickDoNothing() {
		inventory.set(HAND, STONE);
		inventory.set(4, STONE);
		inventory.set(20, STONE);
		assertEquals(NOTHING, survival(new Builder(), STONE));
		assertEquals(NOTHING, survival(new Builder().reuse(Reuse.PICK_SLOTS_ONLY), STONE));
		assertEquals(NOTHING, creative(new Builder(), STONE, false));
	}

	@Test
	void copyingDataStillWorksWithAPlainOneInTheHand() {
		inventory.set(HAND, STONE);
		assertEquals(new PickPlan.CreativeCopyData(slot4(), 9), creative(new Builder(), STONE, true));
	}

	// Step 1: already in the hotbar

	/** The requester's stone case: stone in the hotbar is selected; nothing is replaced. */
	@Test
	void anItemInTheHotbarIsSelectedEvenWithMoreInTheInventory() {
		inventory.set(5, STONE);
		inventory.set(20, STONE);
		assertEquals(select(6), survival(new Builder(), STONE));
	}

	@ParameterizedTest
	@EnumSource(names = {"SOFT", "HARD"})
	void aLockedSlotHoldingTheItemMayBeSelected(Role role) {
		inventory.set(1, STONE);
		assertEquals(select(2), survival(new Builder().role(2, role), STONE));
	}

	@Test
	void amongSeveralAPickSlotWinsThenTheLowest() {
		inventory.set(1, STONE);
		inventory.set(2, STONE);
		assertEquals(select(2), survival(new Builder(), STONE));
		inventory.set(5, STONE);
		assertEquals(select(6), survival(new Builder(), STONE));
	}

	@Test
	void aFilterPointingElsewhereDoesNotChangeReuse() {
		inventory.set(4, OAK_STAIRS);
		assertEquals(select(5), survival(new Builder().filter(8, "#minecraft:stairs"), OAK_STAIRS));
	}

	@Test
	void differentComponentsAreADifferentItem() {
		inventory.set(4, new Item("minecraft:stone", Set.of(), "renamed"));
		assertEquals(NOTHING, survival(new Builder(), STONE));
	}

	@Test
	void pickSlotsOnlyIgnoresOtherSlotsUntilTheFallback() {
		Builder pickOnly = new Builder().reuse(Reuse.PICK_SLOTS_ONLY);
		inventory.set(1, STONE);
		assertEquals(select(2), survival(pickOnly, STONE), "nothing better, so the fallback selects it");
		assertEquals(select(2), survivalWithPull(pickOnly, STONE), "in the hotbar, so never pulled from a box");
		inventory.set(20, STONE);
		assertEquals(new PickPlan.SwapFromInventory(20, slot4()), survival(pickOnly, STONE));
		inventory.set(6, STONE);
		assertEquals(select(7), survival(pickOnly, STONE));
	}

	@Test
	void pickSlotsOnlyCountsASlotWhoseFilterMatches() {
		inventory.set(8, OAK_STAIRS);
		inventory.set(20, OAK_STAIRS);
		assertEquals(select(9), survival(
				new Builder().reuse(Reuse.PICK_SLOTS_ONLY).filter(9, "#minecraft:stairs"), OAK_STAIRS));
	}

	// Step 2: in the main inventory

	/** The requester's first scenario: the pickaxe in 2 stays; the stone goes to 4. */
	@Test
	void theLowestStackIsSwappedIntoAPickSlot() {
		inventory.set(1, PICKAXE);
		inventory.set(30, STONE);
		inventory.set(12, STONE);
		assertEquals(new PickPlan.SwapFromInventory(12, slot4()), survival(new Builder(), STONE));
	}

	@Test
	void aFilterSendsTheSwapToItsSlot() {
		inventory.set(12, OAK_STAIRS);
		inventory.set(7, null);
		assertEquals(new PickPlan.SwapFromInventory(12, new Target(7, false)),
				survival(new Builder().filter(8, "#minecraft:stairs"), OAK_STAIRS));
	}

	@Test
	void withoutATargetNothingMoves() {
		inventory.set(12, STONE);
		assertEquals(NOTHING, survival(new Builder().noPickSlots(), STONE));
		assertEquals(NOTHING, survival(new Builder().noPickSlots().serverDecides(), STONE));
	}

	@ParameterizedTest
	@CsvSource({"OFF, false, true", "OFF, true, true", "STANDING_STILL, false, true",
			"STANDING_STILL, true, false", "SELECT_ONLY, false, false", "SELECT_ONLY, true, false"})
	void serverSafePicksLimitTheClick(ServerSafe safe, boolean moving, boolean swaps) {
		inventory.set(12, STONE);
		Request request = new Request(GameMode.SURVIVAL_OR_ADVENTURE, inventory, HAND, STONE, false, moving, Pull.YES);
		assertEquals(swaps ? new PickPlan.SwapFromInventory(12, slot4()) : NOTHING,
				plan(new Builder().safe(safe), request));
		assertEquals(swaps ? new PickPlan.SwapFromInventory(12, slot4()) : new PickPlan.LetServerDecide(slot4()),
				plan(new Builder().safe(safe).serverDecides(), request));
	}

	// Step 3: not in the inventory

	@Test
	void creativePutsACopyAndKeepsTheOldItemWhenThereIsRoom() {
		inventory.set(9, DIRT);
		assertEquals(new PickPlan.CreativePut(slot4(), 10), creative(new Builder(), STONE, false));
		for (int i = 9; i < 36; i++) {
			inventory.set(i, DIRT);
		}
		assertEquals(new PickPlan.CreativePut(slot4(), PickPlan.NO_SLOT), creative(new Builder(), STONE, false));
		inventory.set(3, null);
		assertEquals(new PickPlan.CreativePut(slot4(), PickPlan.NO_SLOT), creative(new Builder(), STONE, false));
	}

	@Test
	void creativeUsesTheInventoryBeforeMakingACopy() {
		inventory.set(12, STONE);
		assertEquals(new PickPlan.SwapFromInventory(12, slot4()), creative(new Builder(), STONE, false));
	}

	@Test
	void creativeWithoutATargetDoesNothing() {
		assertEquals(NOTHING, creative(new Builder().noPickSlots(), STONE, false));
	}

	@Test
	void shulkerPullNeedsTheServerTheSettingAndATarget() {
		assertEquals(new PickPlan.PullFromShulker(slot4()), survivalWithPull(new Builder(), STONE));
		assertEquals(NOTHING, survival(new Builder(), STONE));
		assertEquals(NOTHING, survivalWithPull(new Builder().pull(false), STONE));
		assertEquals(NOTHING, survivalWithPull(new Builder().noPickSlots(), STONE));
	}

	@Test
	void saysThatTheServerCannotPullOnlyWhenAPullWouldHaveHappened() {
		PickPlan told = new PickPlan.ServerCannotPull();
		assertEquals(told, survivalWithoutServerPart(new Builder(), STONE));
		assertEquals(NOTHING, survivalWithoutServerPart(new Builder().pull(false), STONE));
		assertEquals(NOTHING, survivalWithoutServerPart(new Builder().noPickSlots(), STONE));
		assertEquals(new PickPlan.LetServerDecide(slot4()), survivalWithoutServerPart(new Builder().serverDecides(), STONE));
		assertEquals(VANILLA, survivalWithoutServerPart(new Builder().disabled(), STONE));
		inventory.set(20, STONE);
		assertEquals(new PickPlan.SwapFromInventory(20, slot4()), survivalWithoutServerPart(new Builder(), STONE));
		assertEquals(NOTHING, survivalWithoutServerPart(new Builder().safe(ServerSafe.SELECT_ONLY), STONE));
		inventory.set(1, STONE);
		assertEquals(select(2), survivalWithoutServerPart(new Builder(), STONE));
	}

	// Creative Ctrl+pick

	@Test
	void copyingDataEmptiesTheTargetFirst() {
		inventory.set(9, DIRT);
		assertEquals(new PickPlan.CreativeCopyData(slot4(), 10), creative(new Builder(), STONE, true));
		inventory.set(3, null);
		assertEquals(new PickPlan.CreativeCopyData(slot4(), PickPlan.NO_SLOT), creative(new Builder(), STONE, true));
	}

	@Test
	void copyingDataIgnoresACopyAlreadyInTheHotbar() {
		inventory.set(5, STONE);
		assertEquals(new PickPlan.CreativeCopyData(slot4(), 9), creative(new Builder(), STONE, true));
	}

	@Test
	void copyingDataDoesNothingWithoutATargetOrRoom() {
		assertEquals(NOTHING, creative(new Builder().noPickSlots(), STONE, true));
		for (int i = 9; i < 36; i++) {
			inventory.set(i, DIRT);
		}
		assertEquals(NOTHING, creative(new Builder().serverDecides(), STONE, true));
	}

	@Test
	void ctrlMeansNothingInSurvival() {
		inventory.set(12, STONE);
		Request request = new Request(GameMode.SURVIVAL_OR_ADVENTURE, inventory, HAND, STONE, true, false, Pull.NO);
		assertEquals(new PickPlan.SwapFromInventory(12, slot4()), plan(new Builder(), request));
	}

	// Step 4: the fallback

	@Test
	void theServerDecidesOnlyWhenAskedToAndOnlyWithATarget() {
		assertEquals(NOTHING, survival(new Builder(), STONE));
		assertEquals(new PickPlan.LetServerDecide(slot4()), survival(new Builder().serverDecides(), STONE));
		assertEquals(NOTHING, survival(new Builder().serverDecides().noPickSlots(), STONE));
	}

	@Test
	void anUnknownItemGoesStraightToTheFallback() {
		assertEquals(NOTHING, survivalWithPull(new Builder(), null));
		assertEquals(NOTHING, creative(new Builder(), null, true));
		assertEquals(new PickPlan.LetServerDecide(slot4()), survival(new Builder().serverDecides(), null));
		inventory.set(1, null);
		assertEquals(NOTHING, survival(new Builder(), null), "an empty slot is not a match for an unknown item");
	}
}
