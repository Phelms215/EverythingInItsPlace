package phelms.eiip.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import phelms.eiip.client.marker.SlotMarkers;
import phelms.eiip.config.Display;
import phelms.eiip.config.Display.Marker;
import phelms.eiip.config.ModConfig;
import phelms.eiip.rules.Role;

/** How the slot markers look, with a preview of every kind (DESIGN.md 4.8 and 10). */
final class DisplayTab {
	private static final int[] PRESETS = {0x55FF55, 0x55AAFF, 0xFFAA00, 0xFF5555, 0xFFFF55, 0xFF55FF, 0x55FFFF, 0xFFFFFF};
	private static final int THIRD = 102;
	private static final int COLORS = 78;
	private static final int PREVIEW = 114;

	private record Sample(Role role, boolean hasFilter) {}

	private static final List<Sample> SAMPLES = List.of(new Sample(Role.SOFT, false), new Sample(Role.HARD, false),
			new Sample(Role.PICK, false), new Sample(Role.PICK, true), new Sample(Role.SOFT, true),
			new Sample(Role.HARD, true), new Sample(Role.FREE, false));

	private final ModConfig config;
	private final Runnable save;
	private final List<Button> swatches = new ArrayList<>();
	private boolean unsaved;
	private int left;
	private int top;

	DisplayTab(ModConfig config, Runnable save) {
		this.config = config;
		this.save = save;
	}

	/** Saves what changed. Not called while a slider is being dragged, which changes it many times a second. */
	void save() {
		if (unsaved) {
			unsaved = false;
			save.run();
		}
	}

	void reset() {
		set(Display.DEFAULT);
	}

	private void set(Display display) {
		config.setDisplay(display);
		unsaved = true;
	}

	void addWidgets(Font font, int newLeft, int newTop, Consumer<AbstractWidget> add) {
		left = newLeft;
		top = newTop;
		swatches.clear();
		Display now = config.display();
		add.accept(onOff("markers", now.markers(), 0, 0, THIRD, Display::withMarkers));
		add.accept(onOff("hud", now.hud(), 104, 0, THIRD, Display::withHud));
		add.accept(onOff("screens", now.screens(), 208, 0, THIRD, Display::withScreens));
		add.accept(onOff("icon", now.icon(), 0, 22, THIRD, Display::withIcon));
		add.accept(onOff("frame", now.frame(), 104, 22, THIRD, Display::withFrame));
		add.accept(onOff("underline", now.underline(), 208, 22, THIRD, Display::withUnderline));
		add.accept(onOff("tint", now.tint(), 0, 44, THIRD, Display::withTint));
		add.accept(new Percent("tint_opacity", left + 104, top + 44, now.tintOpacity(), Display::withTintOpacity));
		add.accept(new Percent("marker_opacity", left + 208, top + 44, now.markerOpacity(), Display::withMarkerOpacity));
		for (Marker marker : Marker.values()) {
			addColor(font, marker, add);
		}
	}

	private CycleButton<Boolean> onOff(String key, boolean now, int x, int y, int width,
			BiFunction<Display, Boolean, Display> change) {
		return CycleButton.onOffBuilder(now).create(left + x, top + y, width, 20, SettingsScreen.text("display." + key),
				(b, value) -> set(change.apply(config.display(), value)));
	}

	private void addColor(Font font, Marker marker, Consumer<AbstractWidget> add) {
		int x = left + marker.ordinal() * COLORS;
		Component name = SettingsScreen.text("display.color_of", nameOf(marker));
		EditBox box = new EditBox(font, x + 18, top + 80, 58, 16, name);
		box.setMaxLength(7);
		box.setValue(Display.formatColor(config.display().colors().get(marker)));
		box.setResponder(typed -> {
			var rgb = Display.parseColor(typed);
			box.setTextColor(rgb.isPresent() ? EditBox.DEFAULT_TEXT_COLOR : 0xFFFF5555);
			rgb.ifPresent(value -> set(config.display().withColor(marker, value)));
		});
		Button swatch = Button.builder(Component.empty(), b -> box.setValue(Display.formatColor(presetAfter(marker))))
				.bounds(x, top + 80, 16, 16).tooltip(SettingsScreen.text("display.preset"))
				.createNarration(message -> SettingsScreen.text("display.preset_of", nameOf(marker))).build();
		swatches.add(swatch);
		add.accept(swatch);
		add.accept(box);
	}

	private static Component nameOf(Marker marker) {
		return SettingsScreen.text("display.color." + marker.name().toLowerCase(Locale.ROOT));
	}

	private int presetAfter(Marker marker) {
		int now = config.display().colors().get(marker);
		for (int i = 0; i < PRESETS.length; i++) {
			if (PRESETS[i] == now) {
				return PRESETS[(i + 1) % PRESETS.length];
			}
		}
		return PRESETS[0];
	}

	void draw(GuiGraphicsExtractor graphics, Font font) {
		Display display = config.display();
		for (Marker marker : Marker.values()) {
			graphics.text(font, nameOf(marker), left + marker.ordinal() * COLORS, top + 69, SettingsScreen.WHITE);
			Button swatch = swatches.get(marker.ordinal());
			graphics.fill(swatch.getX() + 3, swatch.getY() + 3, swatch.getRight() - 3, swatch.getBottom() - 3,
					0xFF000000 | display.colors().get(marker));
		}
		graphics.text(font, SettingsScreen.text("display.preview"), left, top + PREVIEW + 4, SettingsScreen.WHITE);
		for (int i = 0; i < SAMPLES.size(); i++) {
			int x = left + 70 + i * 30;
			graphics.fill(x - 1, top + PREVIEW - 1, x + 17, top + PREVIEW + 17, 0xFF8B8B8B);
			SlotMarkers.draw(graphics, display, SAMPLES.get(i).role(), SAMPLES.get(i).hasFilter(), x, top + PREVIEW);
		}
	}

	private final class Percent extends AbstractSliderButton {
		private static final int RANGE = Display.MAX_OPACITY - Display.MIN_OPACITY;
		private final String key;
		private final BiFunction<Display, Integer, Display> change;

		Percent(String key, int x, int y, int now, BiFunction<Display, Integer, Display> change) {
			super(x, y, THIRD, 20, CommonComponents.EMPTY, (now - Display.MIN_OPACITY) / (double) RANGE);
			this.key = key;
			this.change = change;
			updateMessage();
		}

		private int percent() {
			return Display.MIN_OPACITY + (int) Math.round(value * RANGE);
		}

		@Override
		protected void updateMessage() {
			setMessage(SettingsScreen.text("display." + key, percent()));
		}

		@Override
		protected void applyValue() {
			set(change.apply(config.display(), percent()));
		}
	}
}
