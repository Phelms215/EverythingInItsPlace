package phelms.eiip.gametest;

import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import phelms.eiip.rules.Role;

/** The design's real-client check 4: Q, Ctrl+Q and F, with slot 1 selected. */
public final class HardLockTest implements FabricClientGameTest {
	private static final int OFFHAND = 40;
	private static final Function<Options, KeyMapping> DROP = options -> options.keyDrop;
	private static final Function<Options, KeyMapping> SWAP = options -> options.keySwapOffhand;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			PickWorld world = new PickWorld(context, singleplayer);
			for (String gameMode : new String[] {"survival", "creative"}) {
				PickSettings.withRole(0, Role.HARD, () -> theItemStays(context, world, gameMode));
				PickSettings.withRole(0, Role.SOFT, () -> theItemLeaves(context, world, gameMode));
				PickSettings.withRole(0, Role.HARD, () ->
						PickSettings.withModOff(() -> theItemLeaves(context, world, gameMode)));
			}
			PickSettings.withRole(0, Role.HARD, () -> anEmptySlotCanBeFilled(context, world));
		}
	}

	private static void torchesAndShield(PickWorld world, String gameMode) {
		world.reset(gameMode);
		world.give(0, "torch 10");
		world.command("item replace entity @a weapon.offhand with shield");
	}

	private static void theItemStays(ClientGameTestContext context, PickWorld world, String gameMode) {
		torchesAndShield(world, gameMode);
		press(context, DROP);
		context.getInput().holdControl();
		press(context, DROP);
		context.getInput().releaseControl();
		press(context, SWAP);
		world.expect("hard lock, " + gameMode, 1, "torch", "-", "-", "-", "-", "-", "-", "-", "-");
		world.expectSlot("nothing dropped", 0, "torch 10");
		world.expectSlot("nothing swapped", OFFHAND, "shield 1");
	}

	private static void theItemLeaves(ClientGameTestContext context, PickWorld world, String gameMode) {
		torchesAndShield(world, gameMode);
		press(context, DROP);
		world.expectSlot("Q drops one, " + gameMode, 0, "torch 9");
		press(context, SWAP);
		world.expect("F swaps, " + gameMode, 1, "shield", "-", "-", "-", "-", "-", "-", "-", "-");
		world.expectSlot("with the offhand", OFFHAND, "torch 9");
		press(context, SWAP);
		context.getInput().holdControl();
		press(context, DROP);
		context.getInput().releaseControl();
		world.expect("Ctrl+Q drops the stack, " + gameMode, 1, "-", "-", "-", "-", "-", "-", "-", "-", "-");
		world.command("kill @e[type=item]");
	}

	private static void anEmptySlotCanBeFilled(ClientGameTestContext context, PickWorld world) {
		torchesAndShield(world, "survival");
		world.command("item replace entity @a hotbar.0 with air");
		press(context, SWAP);
		world.expect("F into an empty hard slot", 1, "shield", "-", "-", "-", "-", "-", "-", "-", "-");
	}

	private static void press(ClientGameTestContext context, Function<Options, KeyMapping> key) {
		context.waitTicks(2);
		context.getInput().pressKey(key);
		context.waitTicks(4);
	}
}
