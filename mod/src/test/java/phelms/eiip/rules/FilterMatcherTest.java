package phelms.eiip.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static phelms.eiip.rules.Fixtures.*;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import phelms.eiip.rules.FilterMatcher.Match;
import phelms.eiip.rules.Fixtures.Item;

class FilterMatcherTest {
	@Test
	void matchesByIdTagAndEitherOfSeveralEntries() {
		assertEquals(Match.ID, filter("minecraft:oak_stairs").match(OAK_STAIRS));
		assertEquals(Match.TAG, filter("#minecraft:stairs").match(OAK_STAIRS));
		assertEquals(Match.NONE, filter("#minecraft:stairs").match(STONE));
		assertEquals(Match.ID, filter("dirt", "stone").match(STONE));
		assertEquals(Match.NONE, FilterMatcher.NONE.match(STONE));
	}

	@Test
	void anIdMatchWinsOverATagMatchInAnyOrder() {
		assertEquals(Match.ID, filter("#minecraft:stairs", "oak_stairs").match(OAK_STAIRS));
		assertEquals(Match.ID, filter("oak_stairs", "#minecraft:stairs").match(OAK_STAIRS));
	}

	@Test
	void unknownEntriesMatchNothing() {
		assertEquals(Match.NONE, filter("#mymod:frames", "mymod:gone").match(OAK_STAIRS));
	}

	@Test
	void anIdNeverMatchesATagOfTheSameName() {
		assertEquals(Match.NONE, filter("minecraft:stairs").match(OAK_STAIRS));
	}

	@Test
	void componentsAreIgnored() {
		ItemKey renamed = new Item("minecraft:stone", Set.of(), "renamed");
		assertEquals(Match.ID, filter("stone").match(renamed));
	}

	@Test
	void aReloadedTagSetChangesTheResult() {
		assertEquals(Match.NONE, filter("#minecraft:stairs").match(item("mud_slope")));
		assertEquals(Match.TAG, filter("#minecraft:stairs").match(item("mud_slope", "minecraft:stairs")));
	}

	@ParameterizedTest
	@CsvSource({"minecraft:ladder,minecraft:ladder", "ladder,minecraft:ladder", "' :ladder ',minecraft:ladder",
			"#stairs,#minecraft:stairs", "#mymod:a/b.c-d,#mymod:a/b.c-d"})
	void parsesAndPrintsEntries(String text, String expected) {
		assertEquals(expected, FilterEntry.parse(text).orElseThrow().toString());
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "#", "minecraft:", "Stone", "a:b:c", "*stone*", "my/mod:x", "##stairs", "two words"})
	void rejectsWhatMinecraftWouldReject(String text) {
		assertTrue(FilterEntry.parse(text).isEmpty());
	}
}
