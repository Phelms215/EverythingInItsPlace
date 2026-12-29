package phelms.eiip.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.level.block.Blocks;
import phelms.eiip.client.EverythingInItsPlaceClient;
import phelms.eiip.config.ProfileStore;
import phelms.eiip.config.ServerKey;
import phelms.eiip.rules.Loadout;
import phelms.eiip.rules.Role;

/** The lock keys and the design's real-client check 15, with singleplayer as the server. */
public final class KeysTest implements FabricClientGameTest {
	private static final String KEY = "key.everything-in-its-place.";

	private ClientGameTestContext context;
	private ProfileStore profiles;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		profiles = EverythingInItsPlaceClient.config().profiles();
		String first = profiles.active().id();
		Loadout before = profiles.active().loadout();
		String second = profiles.create("Mining").id();
		List<String> names = List.of("on_off", "soft_lock", "hard_lock", "next_profile", "markers");
		for (int i = 0; i < names.size(); i++) {
			if (!KeyMapping.get(KEY + names.get(i)).isUnbound()) {
				throw new AssertionError(names.get(i) + " is bound by default");
			}
			bind(names.get(i), InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_F6 + i));
		}
		try {
			try (TestSingleplayerContext world = context.worldBuilder().create()) {
				PickWorld picks = new PickWorld(context, world);
				locks(picks);
				onOff(picks);
				press("markers", "Markers: hidden");
				SavedConfig.expectDisplay("hidden", "markers", "false");
				press("markers", "Markers: shown");
				SavedConfig.expectDisplay("shown", "markers", "true");
				press("next_profile", "Profile: Mining");
			}
			try (TestSingleplayerContext world = context.worldBuilder().create()) {
				active("after a rejoin", "Mining");
				press("next_profile", "Profile: Default");
				if (!first.equals(profiles.servers().get(ServerKey.SINGLEPLAYER))) {
					throw new AssertionError("the switch was not remembered");
				}
				press("next_profile", "Profile: Mining");
			}
			profiles.delete(second);
			if (profiles.servers().containsKey(ServerKey.SINGLEPLAYER)) {
				throw new AssertionError("a deleted profile's server is still remembered");
			}
			try (TestSingleplayerContext world = context.worldBuilder().create()) {
				active("its profile was deleted", "Default");
			}
		} finally {
			for (String name : names) {
				bind(name, InputConstants.UNKNOWN);
			}
			profiles.delete(second);
			profiles.setLoadout(first, before);
		}
	}

	private void locks(PickWorld world) {
		world.reset("creative");
		select(5);
		press("soft_lock", "Slot 5: soft lock");
		saved(Role.SOFT);
		world.pick(Blocks.STONE);
		world.pick(Blocks.CLAY);
		world.expect("5 is locked, so 4 then 6", 6, "-", "-", "-", "stone", "-", "clay", "-", "-", "-");

		select(5);
		press("hard_lock", "Slot 5: hard lock");
		saved(Role.HARD);
		press("hard_lock", "Slot 5: free");
		saved(Role.FREE);

		select(1);
		press("soft_lock", "Slot 1: free");
	}

	/** Off is the normal game: the same pick then takes the place of a hard-locked sword, and Q drops it. */
	private void onOff(PickWorld world) {
		KeyMapping[] sorted = context.computeOnClient(client -> {
			KeyMapping[] keys = client.options.keyMappings.clone();
			Arrays.sort(keys);
			return keys;
		});
		String first = Arrays.stream(sorted).map(KeyMapping::getName).filter(name -> name.startsWith(KEY)).findFirst().orElseThrow();
		if (!first.equals(KEY + "on_off")) {
			throw new AssertionError("first in Controls is " + first);
		}

		PickSettings.withRole(0, Role.HARD, () -> {
			swordAndStone(world);
			press("on_off", "Everything In Its Place: off");
			SavedConfig.expect("off", "enabled", "false");
			world.pick(Blocks.STONE);
			world.expect("off, so vanilla swaps the sword out", 1,
					"stone", "torch", "torch", "torch", "torch", "torch", "torch", "torch", "torch");
			swordAndStone(world);
			context.getInput().pressKey(options -> options.keyDrop);
			context.waitTicks(4);
			world.expect("off, so Q drops the sword", 1,
					"-", "torch", "torch", "torch", "torch", "torch", "torch", "torch", "torch");

			swordAndStone(world);
			press("on_off", "Everything In Its Place: on");
			SavedConfig.expect("on", "enabled", "true");
			context.getInput().pressKey(options -> options.keyDrop);
			world.pick(Blocks.STONE);
			world.expect("on, so the sword stays", 4,
					"wooden_sword", "torch", "torch", "stone", "torch", "torch", "torch", "torch", "torch");
		});
	}

	/** Waits until the client has the items: the server never corrects a Q pressed before that. */
	private void swordAndStone(PickWorld world) {
		world.reset("survival");
		world.give(0, "wooden_sword");
		for (int slot = 1; slot < 9; slot++) {
			world.give(slot, "torch " + slot);
		}
		world.give(20, "stone 5");
		context.waitTicks(3);
	}

	private void select(int slot) {
		context.getInput().pressKey(options -> options.keyHotbarSlots[slot - 1]);
		context.waitTick();
	}

	private void press(String key, String announced) {
		context.runOnClient(ActionBar::clear);
		context.getInput().pressKey(KeyMapping.get(KEY + key));
		context.waitTicks(2);
		String shown = context.computeOnClient(client -> ActionBar.text(client));
		if (!shown.equals(announced)) {
			throw new AssertionError(key + ": wanted the action bar to say " + announced + ", found " + shown);
		}
	}

	private void bind(String name, InputConstants.Key key) {
		context.runOnClient(client -> {
			KeyMapping.get(KEY + name).setKey(key);
			KeyMapping.resetMapping();
		});
	}

	private void active(String what, String wanted) {
		String found = context.computeOnClient(client -> profiles.active().name());
		if (!found.equals(wanted)) {
			throw new AssertionError(what + ": wanted " + wanted + ", found " + found);
		}
	}

	/** Slot 5's role in the config file; the others keep their defaults. */
	private static void saved(Role wanted) {
		SavedConfig.expect("slot 5", "roles", "[\"SOFT\",\"SOFT\",\"SOFT\",\"PICK\",\"" + wanted
				+ "\",\"PICK\",\"PICK\",\"FREE\",\"FREE\"]");
	}
}
