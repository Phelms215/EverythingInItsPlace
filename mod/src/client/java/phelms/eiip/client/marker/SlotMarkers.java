package phelms.eiip.client.marker;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import phelms.eiip.EverythingInItsPlace;
import phelms.eiip.config.Display;
import phelms.eiip.config.Display.Marker;
import phelms.eiip.config.ModConfig;
import phelms.eiip.rules.Loadout;
import phelms.eiip.rules.Role;

/** Draws one slot's marker over its item (DESIGN.md 4.8). */
public final class SlotMarkers {
	private static final Identifier SOFT = sprite("soft");
	private static final Identifier HARD = sprite("hard");
	private static final Identifier FILTER = sprite("filter");
	private static final int ITEM = 16;
	private static final int ICON_WIDTH = 7;
	private static final int ICON_HEIGHT = 8;

	private SlotMarkers() {}

	private static Identifier sprite(String name) {
		return Identifier.fromNamespaceAndPath(EverythingInItsPlace.MOD_ID, "marker/" + name);
	}

	/** Draws the active profile's marker for this hotbar slot (0-8); none while the mod is off. */
	static void draw(GuiGraphicsExtractor graphics, ModConfig config, int slot, int x, int y) {
		Loadout loadout = config.profiles().active().loadout();
		if (loadout.enabled()) {
			draw(graphics, config.display(), loadout.roles().get(slot), !loadout.filters().get(slot).isEmpty(), x, y);
		}
	}

	/** @param x the left of the item, not of the slot around it */
	public static void draw(GuiGraphicsExtractor graphics, Display display, Role role, boolean hasFilter, int x, int y) {
		Marker marker = Display.markerOf(role, hasFilter).orElse(null);
		if (marker == null) {
			return;
		}
		int color = argb(display.colors().get(marker), display.markerOpacity());
		if (display.tint()) {
			graphics.fill(x, y, x + ITEM, y + ITEM, argb(display.colors().get(marker), display.tintOpacity()));
		}
		if (display.frame()) {
			graphics.fill(x - 1, y - 1, x + ITEM + 1, y, color);
			graphics.fill(x - 1, y + ITEM, x + ITEM + 1, y + ITEM + 1, color);
			graphics.fill(x - 1, y, x, y + ITEM, color);
			graphics.fill(x + ITEM, y, x + ITEM + 1, y + ITEM, color);
		}
		if (display.underline()) {
			graphics.fill(x, y + ITEM + 1, x + ITEM, y + ITEM + 3, color);
		}
		if (display.icon()) {
			if (role.isLocked()) {
				icon(graphics, role == Role.HARD ? HARD : SOFT, x - 1, y - 1,
						argb(display.colors().get(role == Role.HARD ? Marker.HARD : Marker.SOFT), display.markerOpacity()));
			}
			if (hasFilter) {
				icon(graphics, FILTER, x + ITEM + 1 - ICON_WIDTH, y - 1, color);
			}
		}
	}

	private static void icon(GuiGraphicsExtractor graphics, Identifier sprite, int x, int y, int color) {
		graphics.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, ICON_WIDTH, ICON_HEIGHT, color);
	}

	private static int argb(int rgb, int percent) {
		return Math.round(percent * 255 / 100f) << 24 | rgb;
	}
}
