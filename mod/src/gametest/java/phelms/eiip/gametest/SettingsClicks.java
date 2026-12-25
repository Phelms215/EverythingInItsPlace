package phelms.eiip.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;

/** Works the settings screens with the real mouse. */
final class SettingsClicks {
	private static final String KEY = "key.everything-in-its-place.settings";

	private final ClientGameTestContext context;

	SettingsClicks(ClientGameTestContext context) {
		this.context = context;
	}

	void bindKey() {
		bind(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_F10));
	}

	void unbindKey() {
		bind(InputConstants.UNKNOWN);
	}

	/** 640 by 480 at GUI scale 2 is the 320 by 240 that Minecraft guarantees. */
	void smallestWindow() {
		context.getInput().resizeWindow(640, 480);
		context.waitTicks(2);
	}

	void normalWindow() {
		context.getInput().resizeWindow(854, 480);
		context.waitTicks(2);
	}

	void fits(String screenshot) {
		context.takeScreenshot(screenshot);
		context.runOnClient(client -> {
			int width = client.gui.screen().width;
			int height = client.gui.screen().height;
			if (width != 320 || height != 240) {
				throw new AssertionError("wanted a 320x240 screen, found " + width + "x" + height);
			}
			List<AbstractWidget> widgets = widgets(client);
			for (AbstractWidget a : widgets) {
				String name = screenshot + ": " + a.getMessage().getString();
				if (a.getX() < 0 || a.getY() < 0 || a.getRight() > width || a.getBottom() > height) {
					throw new AssertionError(name + " is off the screen");
				}
				if (!(a instanceof EditBox) && client.font.width(a.getMessage()) > a.getWidth() - 4) {
					throw new AssertionError(name + " doesn't fit");
				}
				for (AbstractWidget b : widgets) {
					if (a != b && a.getX() < b.getRight() && b.getX() < a.getRight()
							&& a.getY() < b.getBottom() && b.getY() < a.getBottom()) {
						throw new AssertionError(name + " overlaps " + b.getMessage().getString());
					}
				}
			}
		});
	}

	/** Buttons and text fields, in the order they were added. */
	private static List<AbstractWidget> widgets(Minecraft client) {
		List<AbstractWidget> found = new ArrayList<>();
		collect(client.gui.screen(), found);
		return found;
	}

	private static void collect(ContainerEventHandler parent, List<AbstractWidget> found) {
		for (GuiEventListener child : parent.children()) {
			if (child instanceof Button || child instanceof CycleButton<?> || child instanceof AbstractSliderButton || child instanceof EditBox) {
				found.add((AbstractWidget) child);
			} else if (child instanceof ContainerEventHandler container) {
				collect(container, found);
			}
		}
	}

	/** Clicks the nth (from 0) button with this label. A longer label matches by its start, for "Name: value". */
	void click(String label, int nth) {
		clickAt(context.computeOnClient(client -> {
			List<AbstractWidget> found = widgets(client).stream().filter(w -> {
				String text = w.getMessage().getString();
				return !(w instanceof EditBox) && (text.equals(label) || text.startsWith(label.endsWith(": ") ? label : label + ": "));
			}).toList();
			if (found.size() <= nth) {
				throw new AssertionError("no button " + label + " number " + nth + " on " + client.gui.screen());
			}
			return center(client, found.get(nth));
		}));
	}

	void clickInput() {
		clickInput(0);
	}

	/** Clicks the nth (from 0) text field. */
	void clickInput(int nth) {
		clickAt(context.computeOnClient(client -> center(client,
				widgets(client).stream().filter(w -> w instanceof EditBox).skip(nth).findFirst().orElseThrow())));
	}

	/** Clicks near the left end of a slider whose text starts like this. */
	void clickSliderStart(String label) {
		clickAt(context.computeOnClient(client -> {
			AbstractWidget slider = widgets(client).stream().filter(w -> w instanceof AbstractSliderButton
					&& w.getMessage().getString().startsWith(label)).findFirst().orElseThrow();
			double[] center = center(client, slider);
			return new double[] {center[0] - slider.getWidth() * 0.4 * client.getWindow().getGuiScale(), center[1]};
		}));
	}

	private static double[] center(Minecraft client, AbstractWidget widget) {
		double scale = client.getWindow().getGuiScale();
		return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale,
				(widget.getY() + widget.getHeight() / 2.0) * scale};
	}

	private void clickAt(double[] at) {
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private void bind(InputConstants.Key key) {
		context.runOnClient(client -> {
			KeyMapping.get(KEY).setKey(key);
			KeyMapping.resetMapping();
		});
	}

	void expectScreen(String what, String wanted) {
		context.waitTicks(2);
		String found = context.computeOnClient(client ->
				client.gui.screen() == null ? null : client.gui.screen().getClass().getSimpleName());
		if (!Objects.equals(found, wanted)) {
			throw new AssertionError(what + ": wanted " + wanted + ", found " + found);
		}
	}

	void open() {
		context.waitTicks(2);
		context.getInput().pressKey(KeyMapping.get(KEY));
		expectScreen("the Open settings key", "SettingsScreen");
	}
}
