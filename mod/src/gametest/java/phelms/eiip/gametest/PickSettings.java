package phelms.eiip.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import phelms.eiip.client.EverythingInItsPlaceClient;
import phelms.eiip.config.ProfileStore;
import phelms.eiip.rules.FilterEntry;
import phelms.eiip.rules.FilterMatcher;
import phelms.eiip.rules.Loadout;
import phelms.eiip.rules.Loadout.ServerSafe;
import phelms.eiip.rules.Role;

/** Changes the active profile for one check, then puts it back. */
final class PickSettings {
	private PickSettings() {}

	static void withModOff(Runnable check) {
		with(before -> new Loadout(false, before.roles(), before.filters(), before.pickOrder(),
				before.fillEmptyFirst(), before.reuse(), before.creative(), before.shulkerPull(), before.serverSafe(),
				before.serverDecides()), check);
	}

	/** Gives one hotbar slot (0-8) this role. */
	static void withRole(int slot, Role role, Runnable check) {
		with(before -> {
			List<Role> roles = new ArrayList<>(before.roles());
			roles.set(slot, role);
			return new Loadout(before.enabled(), roles, before.filters(), before.pickOrder(),
					before.fillEmptyFirst(), before.reuse(), before.creative(), before.shulkerPull(), before.serverSafe(),
					before.serverDecides());
		}, check);
	}

	static void withoutShulkerPull(Runnable check) {
		with(before -> before.withShulkerPull(false), check);
	}

	static void withServerRules(ServerSafe serverSafe, boolean serverDecides, Runnable check) {
		with(before -> new Loadout(before.enabled(), before.roles(), before.filters(), before.pickOrder(),
				before.fillEmptyFirst(), before.reuse(), before.creative(), before.shulkerPull(), serverSafe,
				serverDecides), check);
	}

	/** Gives one hotbar slot (0-8) this role and a filter with one entry. */
	static void withFilter(int slot, Role role, String entry, Runnable check) {
		withRole(slot, role, () -> with(before -> {
			List<FilterMatcher> filters = new ArrayList<>(before.filters());
			filters.set(slot, new FilterMatcher(List.of(FilterEntry.parse(entry).orElseThrow())));
			return new Loadout(before.enabled(), before.roles(), filters, before.pickOrder(),
					before.fillEmptyFirst(), before.reuse(), before.creative(), before.shulkerPull(), before.serverSafe(),
					before.serverDecides());
		}, check));
	}

	private static void with(UnaryOperator<Loadout> change, Runnable check) {
		ProfileStore profiles = EverythingInItsPlaceClient.config().profiles();
		String id = profiles.active().id();
		Loadout before = profiles.active().loadout();
		profiles.setLoadout(id, change.apply(before));
		try {
			check.run();
		} finally {
			profiles.setLoadout(id, before);
		}
	}
}
