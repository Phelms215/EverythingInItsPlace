package phelms.eiip.client.marker;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import phelms.eiip.config.ModConfig;
import phelms.eiip.rules.Loadout;

/** Markers on the hotbar. They wrap it, so whatever hides the hotbar hides them too, spectating included (DESIGN.md 5). */
public final class HudMarkers {
	private HudMarkers() {}

	public static void register(ModConfig config) {
		HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, hotbar -> new HudElement() {
			@Override
			public void update(DeltaTracker delta) {
				hotbar.update(delta);
			}

			@Override
			public void extractRenderState(GuiGraphicsExtractor graphics) {
				hotbar.extractRenderState(graphics);
				draw(graphics, config);
			}
		});
	}

	private static void draw(GuiGraphicsExtractor graphics, ModConfig config) {
		if (!config.display().markers() || !config.display().hud()) {
			return;
		}
		// Where Hud.extractItemHotbar puts the items.
		int left = graphics.guiWidth() / 2 - 88;
		int top = graphics.guiHeight() - 19;
		for (int slot = 0; slot < Loadout.HOTBAR_SIZE; slot++) {
			SlotMarkers.draw(graphics, config, slot, left + slot * 20, top);
		}
	}
}
