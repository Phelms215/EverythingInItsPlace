package phelms.eiip.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/** Works the open inventory screen with the real mouse and keys. */
final class Screens {
	private static final int LEFT = InputConstants.MOUSE_BUTTON_LEFT;
	private static final int RIGHT = InputConstants.MOUSE_BUTTON_RIGHT;
	private final ClientGameTestContext context;

	Screens(ClientGameTestContext context) {
		this.context = context;
	}

	void open(Function<Options, KeyMapping> key) {
		context.waitTicks(2);
		context.getInput().pressKey(key);
		context.waitFor(client -> client.gui.screen() instanceof AbstractContainerScreen<?>);
		context.waitTicks(2);
	}

	/** Also empties the cursor: the creative screen would keep its item for the next check. */
	void close() {
		context.runOnClient(client -> {
			client.player.containerMenu.setCarried(ItemStack.EMPTY);
			client.player.closeContainer();
		});
		context.waitTicks(2);
	}

	void openCreativeTab(ResourceKey<CreativeModeTab> tab) {
		context.runOnClient(client -> {
			try {
				Method select = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", CreativeModeTab.class);
				select.setAccessible(true);
				select.invoke(client.gui.screen(), BuiltInRegistries.CREATIVE_MODE_TAB.getValue(tab));
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
		context.waitTicks(2);
	}

	/** The creative inventory tab's bin. */
	static Slot bin(Minecraft client) {
		try {
			Field bin = CreativeModeInventoryScreen.class.getDeclaredField("destroyItemSlot");
			bin.setAccessible(true);
			return (Slot) bin.get(client.gui.screen());
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/** A slot showing this item and count, such as "torch 10". */
	static Predicate<Slot> showing(String item) {
		return slot -> (PickWorld.name(slot.getItem()) + " " + slot.getItem().getCount()).equals(item);
	}

	/** The middle of a slot, in window pixels. */
	double[] center(Predicate<Slot> wanted) {
		return context.computeOnClient(client -> {
			List<SlotWidget> found = new ArrayList<>();
			collect((ContainerEventHandler) client.gui.screen(), found);
			SlotWidget widget = found.stream().filter(w -> wanted.test(w.slot())).findFirst()
					.orElseThrow(() -> new AssertionError("no such slot on the screen"));
			double scale = client.getWindow().getGuiScale();
			return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale,
					(widget.getY() + widget.getHeight() / 2.0) * scale};
		});
	}

	/** Returns where the cursor is now, in window pixels. */
	double[] hover(Predicate<Slot> wanted) {
		double[] at = center(wanted);
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(2);
		return at;
	}

	private static void collect(ContainerEventHandler parent, List<SlotWidget> found) {
		for (GuiEventListener child : parent.children()) {
			if (child instanceof SlotWidget widget) {
				found.add(widget);
			} else if (child instanceof ContainerEventHandler container) {
				collect(container, found);
			}
		}
	}

	void click(Predicate<Slot> slot) {
		hover(slot);
		press(LEFT);
	}

	void rightClick(Predicate<Slot> slot) {
		hover(slot);
		press(RIGHT);
	}

	/** Straight to the screen: two test clicks can be too far apart to count as a double-click. */
	void doubleClick(Predicate<Slot> slot) {
		clickDirectly(slot, 0, false, true);
	}

	/** Straight to the screen: a test click carries no modifier keys. */
	void shiftClick(Predicate<Slot> slot) {
		clickDirectly(slot, InputConstants.MOD_SHIFT, false);
	}

	private void clickDirectly(Predicate<Slot> slot, int modifiers, boolean... isSecondClick) {
		double[] at = hover(slot);
		context.runOnClient(client -> {
			double scale = client.getWindow().getGuiScale();
			MouseButtonEvent click = new MouseButtonEvent(at[0] / scale, at[1] / scale, new MouseButtonInfo(LEFT, modifiers));
			for (boolean second : isSecondClick) {
				client.gui.screen().mouseClicked(click, second);
				client.gui.screen().mouseReleased(click);
			}
		});
		context.waitTicks(4);
	}

	void key(Predicate<Slot> slot, Function<Options, KeyMapping> key) {
		hover(slot);
		context.getInput().pressKey(key);
		context.waitTicks(4);
	}

	void expectCursor(String what, String wanted) {
		String found = context.computeOnClient(client -> {
			ItemStack carried = client.player.containerMenu.getCarried();
			return PickWorld.name(carried) + " " + carried.getCount();
		});
		if (!found.equals(wanted)) {
			throw new AssertionError(what + ": wanted " + wanted + " on the cursor, found " + found);
		}
	}

	private void press(int button) {
		context.getInput().pressMouse(button);
		context.waitTicks(4);
	}
}
