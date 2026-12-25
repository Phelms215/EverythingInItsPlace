package phelms.eiip.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import phelms.eiip.config.ProfileStore.NewServerRule;
import phelms.eiip.rules.Loadout;

/** p1 "Default" (the default and active one), p2 "Mining" and p3 "Building". */
class ProfileStoreTest {
	private final ProfileStore store = new ProfileStore();

	@BeforeEach
	void addProfiles() {
		store.create("Mining");
		store.create("Building");
	}

	private List<String> names() {
		return store.profiles().stream().map(Profile::name).toList();
	}

	private static Loadout changed() {
		Loadout d = Loadout.DEFAULT;
		return new Loadout(false, d.roles(), d.filters(), d.pickOrder(), d.fillEmptyFirst(), d.reuse(), d.creative(),
				d.shulkerPull(), d.serverSafe(), d.serverDecides());
	}

	// Joining

	@Test
	void aKnownServerGetsItsProfile() {
		store.mapServer("a", "p2");
		assertTrue(store.join("a"));
		assertEquals("p2", store.active().id());
		assertFalse(store.join("a"), "nothing changed, so nothing is announced");
	}

	@Test
	void aNewServerGetsTheDefaultAndIsRemembered() {
		store.switchTo("p2");
		store.setDefault("p3");
		assertTrue(store.join("new"));
		assertEquals("p3", store.active().id());
		assertEquals(Map.of("new", "p3"), store.servers());
	}

	@Test
	void underTheOtherRuleANewServerKeepsTheLastUsed() {
		store.setNewServerRule(NewServerRule.LAST_USED);
		store.switchTo("p2");
		assertFalse(store.join("new"));
		assertEquals("p2", store.active().id());
		assertEquals(Map.of("new", "p2"), store.servers());
	}

	@Test
	void withAutoSwitchOffJoiningChangesNothing() {
		store.mapServer("a", "p2");
		store.setAutoSwitch(false);
		assertFalse(store.join("a"));
		assertFalse(store.join("new"));
		assertEquals("p1", store.active().id());
		assertEquals(Map.of("a", "p2"), store.servers());
	}

	// Switching

	@Test
	void switchingOnAServerIsRememberedThere() {
		store.join("a");
		store.switchTo("p3");
		store.disconnect();
		store.switchTo("p2");
		assertEquals(Map.of("a", "p3"), store.servers(), "switching in the main menu touches no server");
		assertTrue(store.join("a"));
		assertEquals("p3", store.active().id());
	}

	@Test
	void nextGoesRound() {
		assertEquals("p2", store.neighbour(1).id());
		assertEquals("p3", store.neighbour(-1).id());
		store.switchTo("p3");
		assertEquals("p1", store.neighbour(1).id());
	}

	// Managing

	@Test
	void createStartsFromDefaultsAndDuplicateCopies() {
		store.setLoadout("p2", changed());
		assertEquals(Loadout.DEFAULT, store.create("Fourth").loadout());
		Profile copy = store.duplicate("p2");
		assertEquals("Mining (2)", copy.name());
		assertEquals(changed(), copy.loadout());
		assertEquals("Mining (3)", store.duplicate("p2").name());
		assertEquals("p1", store.active().id(), "making a profile doesn't switch to it");
	}

	@Test
	void namesAreMadeValidAndUnique() {
		assertEquals("mining (2)", store.create(" mining ").name());
		assertEquals("Profile", store.create("  ").name());
		String longest = "x".repeat(32);
		assertEquals(longest, store.create(longest + "yz").name());
		assertEquals("x".repeat(28) + " (2)", store.create(longest).name());
	}

	@Test
	void renamingKeepsTheServersAndSettings() {
		store.mapServer("a", "p2");
		store.setLoadout("p2", changed());
		assertTrue(store.rename("p2", " Caving "));
		assertEquals(List.of("Default", "Caving", "Building"), names());
		store.join("a");
		assertEquals("Caving", store.active().name());
		assertEquals(changed(), store.active().loadout());
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "   ", "building", "123456789012345678901234567890123"})
	void aBadNameIsRefused(String name) {
		assertFalse(store.rename("p2", name));
		assertEquals(List.of("Default", "Mining", "Building"), names());
	}

	@Test
	void aProfileMayChangeTheCaseOfItsOwnName() {
		assertTrue(store.rename("p2", "MINING"));
	}

	@Test
	void deletingForgetsItsServersAndMovesTheDefaultAndActive() {
		store.mapServer("a", "p1");
		store.mapServer("b", "p2");
		assertTrue(store.delete("p1"));
		assertEquals(Map.of("b", "p2"), store.servers());
		assertEquals("p2", store.defaultProfile().id());
		assertEquals("p2", store.active().id());
	}

	@Test
	void deletingAnotherProfileLeavesTheActiveOneAlone() {
		store.setDefault("p3");
		store.switchTo("p2");
		assertTrue(store.delete("p1"));
		assertEquals("p3", store.defaultProfile().id());
		assertEquals("p2", store.active().id());
	}

	@Test
	void theLastProfileStays() {
		assertTrue(store.delete("p1"));
		assertTrue(store.delete("p2"));
		assertFalse(store.delete("p3"));
		assertEquals(List.of("Building"), names());
	}

	@Test
	void aNewIdIsNeverOneInUse() {
		store.delete("p1");
		assertEquals("p4", store.create("Again").id(), "p3 is still there");
	}

	@Test
	void forgettingAServerAndUnknownIds() {
		store.mapServer("a", "p2");
		store.forgetServer("a");
		assertEquals(Map.of(), store.servers());
		assertThrows(IllegalArgumentException.class, () -> store.mapServer("a", "p9"));
		assertThrows(IllegalArgumentException.class, () -> store.switchTo("p9"));
		assertThrows(IllegalArgumentException.class, () -> store.setDefault("p9"));
	}
}
