package phelms.eiip.rules;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import phelms.eiip.rules.Loadout.CreativeMode;
import phelms.eiip.rules.Loadout.Reuse;
import phelms.eiip.rules.Loadout.ServerSafe;

/** Items as strings, and a loadout builder. Slots are written 1-9, as players see them. */
final class Fixtures {
	/** {@code data} stands in for the components that make two stacks of one item differ. */
	record Item(String id, Set<String> tags, String data) implements ItemKey {
		@Override
		public boolean hasTag(String tagId) {
			return tags.contains(tagId);
		}
	}

	static final ItemKey STONE = item("stone");
	static final ItemKey DIRT = item("dirt");
	static final ItemKey SAND = item("sand");
	static final ItemKey PICKAXE = item("iron_pickaxe");
	static final ItemKey OAK_STAIRS = item("oak_stairs", "minecraft:stairs");
	static final ItemKey BIRCH_STAIRS = item("birch_stairs", "minecraft:stairs");

	private Fixtures() {}

	static ItemKey item(String name, String... tags) {
		return new Item("minecraft:" + name, Set.of(tags), "");
	}

	static ItemKey filler(int n) {
		return item("filler_" + n);
	}

	static FilterMatcher filter(String... entries) {
		return new FilterMatcher(Arrays.stream(entries).map(e -> FilterEntry.parse(e).orElseThrow()).toList());
	}

	static List<ItemKey> emptyInventory() {
		return new ArrayList<>(Collections.nCopies(36, null));
	}

	/** Hotbar full of fillers, main inventory empty. */
	static List<ItemKey> fullHotbar() {
		List<ItemKey> inventory = emptyInventory();
		for (int i = 0; i < 9; i++) {
			inventory.set(i, filler(i + 1));
		}
		return inventory;
	}

	static final class Builder {
		boolean enabled = true;
		final List<Role> roles = new ArrayList<>(List.of(Role.SOFT, Role.SOFT, Role.SOFT,
				Role.PICK, Role.PICK, Role.PICK, Role.PICK, Role.FREE, Role.FREE));
		final List<FilterMatcher> filters = new ArrayList<>(Collections.nCopies(9, FilterMatcher.NONE));
		List<Integer> order = List.of();
		boolean emptyFirst = true;
		Reuse reuse = Reuse.WHOLE_HOTBAR;
		CreativeMode creative = CreativeMode.MOD_RULES;
		boolean pull = true;
		ServerSafe safe = ServerSafe.OFF;
		boolean serverDecides;

		Builder role(int slot, Role role) {
			roles.set(slot - 1, role);
			return this;
		}

		Builder noPickSlots() {
			roles.replaceAll(r -> r == Role.PICK ? Role.FREE : r);
			return this;
		}

		Builder filter(int slot, String... entries) {
			filters.set(slot - 1, Fixtures.filter(entries));
			return this;
		}

		Builder order(Integer... slots) {
			order = Arrays.stream(slots).map(s -> s - 1).toList();
			return this;
		}

		Builder emptyFirst(boolean value) {
			emptyFirst = value;
			return this;
		}

		Builder reuse(Reuse value) {
			reuse = value;
			return this;
		}

		Builder creative(CreativeMode value) {
			creative = value;
			return this;
		}

		Builder pull(boolean value) {
			pull = value;
			return this;
		}

		Builder safe(ServerSafe value) {
			safe = value;
			return this;
		}

		Builder serverDecides() {
			serverDecides = true;
			return this;
		}

		Builder disabled() {
			enabled = false;
			return this;
		}

		Loadout build() {
			return new Loadout(enabled, roles, filters, order, emptyFirst, reuse, creative, pull, safe, serverDecides);
		}
	}
}
