package phelms.eiip.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class IdSearchTest {
	private static List<String> search(String typed) {
		return IdSearch.search(Stream.of("minecraft:redstone", "minecraft:stone_bricks", "minecraft:stone",
				"mymod:stone", "minecraft:oak_log"), typed, 4);
	}

	@Test
	void namesThatStartWithTheTextComeFirstThenTheShortest() {
		assertEquals(List.of("mymod:stone", "minecraft:stone", "minecraft:stone_bricks", "minecraft:redstone"),
				search("stone"));
	}

	@Test
	void spacesAndCapitalsAreFine() {
		assertEquals(List.of("minecraft:oak_log"), search(" Oak Log"));
	}

	@Test
	void theNamespaceCounts() {
		assertEquals(List.of("mymod:stone"), search("mymod:"));
	}

	@Test
	void noMoreThanTheLimit() {
		assertEquals(4, search("").size());
	}
}
