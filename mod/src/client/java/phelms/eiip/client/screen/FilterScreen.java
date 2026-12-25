package phelms.eiip.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import phelms.eiip.client.ProfileSwitcher;
import phelms.eiip.rules.FilterEntry;
import phelms.eiip.rules.FilterMatcher;
import phelms.eiip.rules.IdSearch;

/** One slot's filter: its entries, or suggestions while something is typed (DESIGN.md 4.3 and 10). */
final class FilterScreen extends Screen {
	private static final int MAX_SUGGESTIONS = 50;
	private static final int UNKNOWN_COLOR = 0xFF808080;

	private final Screen parent;
	private final ProfileSwitcher profiles;
	private final int slot;
	private EditBox input;
	private Button add;
	private Button clear;
	private Entries list;
	private int left;

	FilterScreen(Screen parent, ProfileSwitcher profiles, int slot) {
		super(SettingsScreen.text("filter.title", slot + 1));
		this.parent = parent;
		this.profiles = profiles;
		this.slot = slot;
	}

	private List<FilterEntry> entries() {
		return profiles.active().loadout().filters().get(slot).entries();
	}

	@Override
	protected void init() {
		left = (width - SettingsScreen.WIDTH) / 2;
		input = addRenderableWidget(new EditBox(font, left, 42, 246, 20, input, SettingsScreen.text("filter.input")));
		input.setMaxLength(256);
		input.setHint(SettingsScreen.text("filter.input").withStyle(EditBox.DEFAULT_HINT_STYLE));
		input.setResponder(typed -> show());
		add = addRenderableWidget(Button.builder(SettingsScreen.text("filter.add"), b -> addTyped())
				.bounds(left + 250, 42, 60, 20).build());
		list = addRenderableWidget(new Entries(height - 30 - 68));
		ItemStack held = minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getMainHandItem();
		addRenderableWidget(Button.builder(SettingsScreen.text("filter.add_held"),
						b -> add(new FilterEntry(false, BuiltInRegistries.ITEM.getKey(held.getItem()).toString())))
				.bounds(left, height - 26, 100, 20).build()).active = !held.isEmpty();
		clear = addRenderableWidget(Button.builder(SettingsScreen.text("filter.clear"), b -> set(List.of()))
				.bounds(left + 105, height - 26, 100, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(left + 210, height - 26, 100, 20).build());
		show();
	}

	@Override
	protected void setInitialFocus() {
		setInitialFocus(input);
	}

	private void show() {
		Optional<FilterEntry> typed = FilterEntry.parse(input.getValue());
		add.active = typed.isPresent();
		clear.active = !entries().isEmpty();
		list.show();
	}

	private void addTyped() {
		FilterEntry.parse(input.getValue()).ifPresent(this::add);
	}

	private void add(FilterEntry entry) {
		if (!entries().contains(entry)) {
			List<FilterEntry> changed = new ArrayList<>(entries());
			changed.add(entry);
			set(changed);
		}
		input.setValue("");
	}

	private void remove(FilterEntry entry) {
		set(entries().stream().filter(e -> !e.equals(entry)).toList());
	}

	private void set(List<FilterEntry> changed) {
		profiles.edit(l -> l.withFilter(slot, new FilterMatcher(changed)));
		show();
	}

	private List<FilterEntry> suggestions() {
		String typed = input.getValue().trim();
		boolean tags = typed.startsWith("#");
		Stream<String> ids = tags
				? BuiltInRegistries.ITEM.getTags().map(tag -> tag.key().location().toString())
				: BuiltInRegistries.ITEM.keySet().stream().map(Identifier::toString);
		return IdSearch.search(ids, tags ? typed.substring(1) : typed, MAX_SUGGESTIONS).stream()
				.map(id -> new FilterEntry(tags, id)).toList();
	}

	/** Whether the game has the item or the tag. Tags come from the server, so without one nobody knows. */
	private boolean isKnown(FilterEntry entry) {
		Identifier id = Identifier.parse(entry.id());
		return entry.isTag()
				? minecraft.level == null || BuiltInRegistries.ITEM.get(TagKey.create(Registries.ITEM, id)).isPresent()
				: BuiltInRegistries.ITEM.containsKey(id);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (input.isFocused() && event.isConfirmation()) {
			addTyped();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(font, title, width / 2, 6, SettingsScreen.WHITE);
		if (list.children().isEmpty()) {
			graphics.centeredText(font, SettingsScreen.text(input.getValue().isBlank() ? "filter.empty" : "filter.no_match"),
					width / 2, 78, 0xFFA0A0A0);
		}
		boolean locked = profiles.active().loadout().roles().get(slot).isLocked();
		int y = 18;
		for (var line : font.split(SettingsScreen.text(locked ? "filter.about_locked" : "filter.about"), SettingsScreen.WIDTH)) {
			graphics.centeredText(font, line, width / 2, y, 0xFFA0A0A0);
			y += 10;
		}
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	private final class Entries extends ContainerObjectSelectionList<Row> {
		Entries(int height) {
			super(FilterScreen.this.minecraft, FilterScreen.this.width, height, 68, 24);
		}

		void show() {
			boolean typing = !input.getValue().isBlank();
			replaceEntries((typing ? suggestions() : entries()).stream().map(e -> new Row(e, typing)).toList());
			setScrollAmount(0);
		}

		@Override
		public int getRowWidth() {
			return SettingsScreen.WIDTH - 14;
		}
	}

	private final class Row extends ContainerObjectSelectionList.Entry<Row> {
		private final MutableComponent label;
		private final ItemStack icon;
		private final int color;
		private final Button button;

		Row(FilterEntry entry, boolean suggestion) {
			boolean known = isKnown(entry);
			int room = list.getRowWidth() - 90;
			label = known ? Component.literal(SettingsScreen.clip(font, entry.toString(), room))
					: SettingsScreen.text("filter.unknown", SettingsScreen.clip(font, entry.toString(),
							room - font.width(SettingsScreen.text("filter.unknown", ""))));
			color = known ? SettingsScreen.WHITE : UNKNOWN_COLOR;
			// Before a world is loaded, making an item stack crashes: its components come with the world.
			icon = known && !entry.isTag() && minecraft.level != null
					? new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(entry.id()))) : ItemStack.EMPTY;
			String action = suggestion ? "filter.add" : "filter.remove";
			button = Button.builder(SettingsScreen.text(action), b -> {
				if (suggestion) {
					add(entry);
				} else {
					remove(entry);
				}
			}).size(60, 20).createNarration(message -> SettingsScreen.text(action + ".narration", entry.toString())).build();
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, boolean hovered) {
			graphics.item(icon, getContentX(), getContentYMiddle() - 8);
			graphics.text(font, label, getContentX() + 20, getContentYMiddle() - 4, color);
			button.setPosition(getContentRight() - 60, getContentYMiddle() - 10);
			button.extractRenderState(graphics);
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return List.of(button);
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return List.of(button);
		}
	}
}
