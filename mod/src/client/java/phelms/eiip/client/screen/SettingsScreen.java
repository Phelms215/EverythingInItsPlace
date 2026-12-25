package phelms.eiip.client.screen;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import phelms.eiip.client.ProfileSwitcher;
import phelms.eiip.client.ServerSupport;
import phelms.eiip.config.ModConfig;
import phelms.eiip.config.Profile;
import phelms.eiip.config.ProfileStore;
import phelms.eiip.config.ProfileStore.NewServerRule;
import phelms.eiip.rules.FilterMatcher;
import phelms.eiip.rules.Loadout;
import phelms.eiip.rules.Role;

/** The settings of the active profile, the profiles, and the markers (DESIGN.md 10). Changes are saved at once. */
public final class SettingsScreen extends Screen {
	private enum Tab { SLOTS, BEHAVIOUR, PROFILES, DISPLAY }

	/** Fits the smallest window Minecraft lays screens out for, 320 by 240. */
	static final int WIDTH = 310;
	private static final int TOP = 62;
	private static final int LABELS = 40;
	private static final int COLUMN = 30;
	private static final int GRAY = 0xFFA0A0A0;
	static final int WHITE = 0xFFFFFFFF;

	private final Screen parent;
	private final ProfileSwitcher profiles;
	private final DisplayTab display;
	private Tab tab = Tab.SLOTS;
	private int selectedPick = -1;
	private int left;
	private ServerList serverList;

	public SettingsScreen(Screen parent, ProfileSwitcher profiles, ModConfig config, Runnable save) {
		super(text("title"));
		this.parent = parent;
		this.profiles = profiles;
		this.display = new DisplayTab(config, save);
	}

	static MutableComponent text(String key, Object... values) {
		return Component.translatable("everything-in-its-place.settings." + key, values);
	}

	/** Cuts a text that is too wide, and shows that it was cut. */
	static String clip(Font font, String text, int width) {
		return font.width(text) <= width ? text : font.plainSubstrByWidth(text, width - font.width("...")) + "...";
	}

	private Loadout loadout() {
		return profiles.active().loadout();
	}

	@Override
	protected void init() {
		left = (width - WIDTH) / 2;
		button("<", "previous_profile", left, 16, () -> profiles.switchBy(-1));
		button(">", "next_profile", left + 150, 16, () -> profiles.switchBy(1));
		addRenderableWidget(CycleButton.onOffBuilder(loadout().enabled()).create(left + 180, 16, 130, 20, text("enabled"),
				(b, value) -> profiles.edit(l -> l.withEnabled(value))));
		for (Tab t : Tab.values()) {
			Button button = addRenderableWidget(Button.builder(text("tab." + lower(t)), b -> {
				tab = t;
				refresh();
			}).bounds(left + t.ordinal() * 78, 39, 76, 20).build());
			button.active = t != tab;
		}
		addFooter();
		switch (tab) {
			case SLOTS -> addSlots();
			case BEHAVIOUR -> addBehaviour();
			case PROFILES -> addProfiles();
			case DISPLAY -> display.addWidgets(font, left, TOP, this::addRenderableWidget);
		}
	}

	private void addFooter() {
		int y = height - 26;
		addRenderableWidget(Button.builder(text("keys"),
				b -> minecraft.gui.setScreen(new KeyBindsScreen(this, minecraft.options))).bounds(left, y, 100, 20).build());
		addRenderableWidget(Button.builder(text("reset"), b -> minecraft.gui.setScreen(new ConfirmScreen(yes -> {
			if (yes) {
				resetTab();
			}
			minecraft.gui.setScreen(this);
		}, text("reset"), text("reset." + lower(tab), profiles.active().name())))).bounds(left + 105, y, 100, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(left + 210, y, 100, 20).build());
	}

	private void resetTab() {
		Loadout d = Loadout.DEFAULT;
		switch (tab) {
			case SLOTS -> profiles.edit(l -> new Loadout(l.enabled(), d.roles(), d.filters(), d.pickOrder(),
					l.fillEmptyFirst(), l.reuse(), l.creative(), l.shulkerPull(), l.serverSafe(), l.serverDecides()));
			case BEHAVIOUR -> profiles.edit(l -> new Loadout(l.enabled(), l.roles(), l.filters(), l.pickOrder(),
					d.fillEmptyFirst(), d.reuse(), d.creative(), d.shulkerPull(), d.serverSafe(), d.serverDecides()));
			case PROFILES -> profiles.change(store -> {
				store.setAutoSwitch(true);
				store.setNewServerRule(NewServerRule.DEFAULT_PROFILE);
			});
			case DISPLAY -> display.reset();
		}
	}

	// Slots

	private int column(int slot) {
		return left + LABELS + slot * COLUMN;
	}

	private void addSlots() {
		for (int i = 0; i < Loadout.HOTBAR_SIZE; i++) {
			int slot = i;
			addRenderableWidget(CycleButton.<Role>builder(role -> text("role." + lower(role)), loadout().roles().get(slot))
					.withValues(Role.values()).displayOnlyValue()
					.withTooltip(role -> Tooltip.create(text("role." + lower(role) + ".about")))
					.create(column(slot), TOP + 20, COLUMN - 1, 20, text("role_of", slot + 1), (b, role) -> {
						profiles.edit(l -> l.withRole(slot, role));
						refresh();
					}));
		}
		for (int i = 0; i < Loadout.HOTBAR_SIZE; i++) {
			int slot = i;
			FilterMatcher filter = loadout().filters().get(slot);
			String entries = filter.entries().stream().map(Object::toString).collect(Collectors.joining("\n"));
			addRenderableWidget(Button.builder(
							Component.literal(filter.isEmpty() ? "-" : String.valueOf(filter.entries().size())),
							b -> minecraft.gui.setScreen(new FilterScreen(this, profiles, slot)))
					.bounds(column(slot), TOP + 42, COLUMN - 1, 20)
					.tooltip(filter.isEmpty() ? text("filter.none") : Component.literal(entries))
					.createNarration(message -> text("filter.narration", slot + 1, filter.entries().size())).build());
		}
		addPickOrder();
	}

	/** Comes last, because the number of buttons changes. */
	private void addPickOrder() {
		List<Integer> rotation = loadout().rotation();
		int y = TOP + 74;
		int x = left + 70;
		for (int slot : rotation) {
			MutableComponent label = Component.literal(String.valueOf(slot + 1));
			addRenderableWidget(Button.builder(
							slot == selectedPick ? label.withStyle(ChatFormatting.YELLOW, ChatFormatting.UNDERLINE) : label, b -> {
								selectedPick = slot;
								refresh();
							}).bounds(x, y, 20, 20).tooltip(text("order.select", slot + 1)).build());
			x += 21;
		}
		int at = rotation.indexOf(selectedPick);
		button("<", "order.earlier", left + 268, y, () -> profiles.edit(l -> l.movePick(selectedPick, -1))).active = at > 0;
		button(">", "order.later", left + 290, y, () -> profiles.edit(l -> l.movePick(selectedPick, 1))).active =
				at >= 0 && at < rotation.size() - 1;
	}

	// Behaviour

	private void addBehaviour() {
		Loadout l = loadout();
		onOff(0, "fill_empty", l.fillEmptyFirst(), Loadout::withFillEmptyFirst);
		choice(1, "reuse", l.reuse(), Loadout.Reuse.values(), Loadout::withReuse);
		choice(2, "creative", l.creative(), Loadout.CreativeMode.values(), Loadout::withCreative);
		onOff(3, "shulker_pull", l.shulkerPull(), Loadout::withShulkerPull);
		choice(4, "server_safe", l.serverSafe(), Loadout.ServerSafe.values(), Loadout::withServerSafe);
		onOff(5, "server_decides", l.serverDecides(), Loadout::withServerDecides);
	}

	private void onOff(int row, String key, boolean now, BiFunction<Loadout, Boolean, Loadout> change) {
		add(row, key, CycleButton.onOffBuilder(now), change);
	}

	private <T extends Enum<T>> void choice(int row, String key, T now, T[] values,
			BiFunction<Loadout, T, Loadout> change) {
		Function<T, Component> name = value -> text(key + "." + lower(value));
		add(row, key, CycleButton.builder(name, now).withValues(Arrays.asList(values)), change);
	}

	private <T> void add(int row, String key, CycleButton.Builder<T> builder, BiFunction<Loadout, T, Loadout> change) {
		addRenderableWidget(builder.withTooltip(value -> Tooltip.create(text(key + ".about")))
				.create(left, TOP + row * 22, WIDTH, 20, text(key),
						(b, value) -> profiles.edit(l -> change.apply(l, value))));
	}

	// Profiles

	/** The buttons work on the active profile, which the arrows at the top choose. */
	private void addProfiles() {
		ProfileStore store = profiles.store();
		Profile active = store.active();
		wide("profiles.new", 0, TOP, 76, () -> askName(text("name.new"), "", name ->
				profiles.change(s -> s.switchTo(s.create(name).id()))));
		wide("profiles.duplicate", 78, TOP, 76, () -> {
			profiles.change(s -> s.switchTo(s.duplicate(active.id()).id()));
			refresh();
		});
		wide("profiles.rename", 156, TOP, 76, () -> askName(text("name.rename"), active.id(), name ->
				profiles.change(s -> s.rename(active.id(), name))));
		long servers = store.servers().values().stream().filter(active.id()::equals).count();
		wide("profiles.delete", 234, TOP, 76, () -> minecraft.gui.setScreen(new ConfirmScreen(yes -> {
			if (yes) {
				profiles.change(s -> s.delete(active.id()));
			}
			minecraft.gui.setScreen(this);
		}, text("profiles.delete.sure", active.name()), text("profiles.delete.servers", servers)))).active =
				store.profiles().size() > 1;
		boolean isDefault = active.id().equals(store.defaultProfile().id());
		wide(isDefault ? "profiles.is_default" : "profiles.set_default", 0, TOP + 22, 154, () -> {
			profiles.change(s -> s.setDefault(active.id()));
			refresh();
		}).active = !isDefault;
		addRenderableWidget(CycleButton.onOffBuilder(store.autoSwitch())
				.withTooltip(value -> Tooltip.create(text("profiles.auto.about")))
				.create(left + 156, TOP + 22, 154, 20, text("profiles.auto"),
						(b, value) -> profiles.change(s -> s.setAutoSwitch(value))));
		addRenderableWidget(CycleButton.<NewServerRule>builder(rule -> text("profiles.new_server." + lower(rule)),
						store.newServerRule()).withValues(NewServerRule.values())
				.withTooltip(value -> Tooltip.create(text("profiles.new_server.about")))
				.create(left, TOP + 44, WIDTH, 20, text("profiles.new_server"),
						(b, value) -> profiles.change(s -> s.setNewServerRule(value))));
		double scroll = serverList == null ? 0 : serverList.scrollAmount();
		serverList = addRenderableWidget(new ServerList(minecraft, profiles, width, height - 30 - TOP - 80, TOP + 80,
				this::refresh));
		serverList.setScrollAmount(scroll);
	}

	private Button wide(String key, int x, int y, int buttonWidth, Runnable press) {
		return addRenderableWidget(Button.builder(text(key), b -> press.run())
				.bounds(left + x, y, buttonWidth, 20).build());
	}

	private void askName(Component question, String id, Consumer<String> answer) {
		minecraft.gui.setScreen(new NameScreen(this, question, profiles.store(), id, answer));
	}

	// Shared

	private Button button(String label, String about, int x, int y, Runnable press) {
		return addRenderableWidget(Button.builder(Component.literal(label), b -> {
			press.run();
			refresh();
		}).bounds(x, y, 20, 20).tooltip(text(about)).createNarration(message -> text(about)).build());
	}

	/** Shows the new settings, and keeps the keyboard focus where it was. */
	private void refresh() {
		int focused = children().indexOf(getFocused());
		rebuildWidgets();
		if (focused >= 0 && focused < children().size()) {
			GuiEventListener same = children().get(focused);
			setFocused(same);
		}
	}

	private static String lower(Enum<?> value) {
		return value.name().toLowerCase(Locale.ROOT);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(font, title, width / 2, 5, WHITE);
		graphics.centeredText(font, clip(font, profiles.active().name(), 124), left + 85, 22, WHITE);
		switch (tab) {
			case SLOTS -> drawSlots(graphics);
			case BEHAVIOUR -> graphics.text(font,
					text("server." + lower(ServerSupport.state())), left, TOP + 136, GRAY);
			case DISPLAY -> display.draw(graphics, font);
			case PROFILES -> {
				graphics.text(font, text("servers"), left, TOP + 69, WHITE);
				if (profiles.store().servers().isEmpty()) {
					graphics.centeredText(font, text("servers.none"), width / 2, TOP + 90, GRAY);
				}
			}
		}
	}

	private void drawSlots(GuiGraphicsExtractor graphics) {
		graphics.text(font, text("hotbar"), left, TOP + 5, WHITE);
		graphics.text(font, text("role"), left, TOP + 26, WHITE);
		graphics.text(font, text("filter"), left, TOP + 48, WHITE);
		for (int slot = 0; slot < Loadout.HOTBAR_SIZE; slot++) {
			graphics.text(font, String.valueOf(slot + 1), column(slot) + 2, TOP + 5, GRAY);
			if (minecraft.player != null) {
				graphics.item(minecraft.player.getInventory().getItem(slot), column(slot) + 11, TOP + 1);
			}
		}
		graphics.text(font, text("order"), left, TOP + 80, WHITE);
		if (loadout().rotation().isEmpty()) {
			graphics.text(font, text("order.none"), left + 70, TOP + 80, GRAY);
		}
		int y = TOP + 102;
		for (var line : font.split(text("filter.no_turns"), WIDTH)) {
			graphics.text(font, line, left, y, GRAY);
			y += 10;
		}
	}

	@Override
	public void tick() {
		if (!isDragging()) {
			display.save();
		}
	}

	@Override
	public void removed() {
		display.save();
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
