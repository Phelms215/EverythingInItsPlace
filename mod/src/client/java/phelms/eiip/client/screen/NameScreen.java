package phelms.eiip.client.screen;

import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import phelms.eiip.config.Profile;
import phelms.eiip.config.ProfileStore;

/** Asks for a profile's name, and only accepts one that is free. */
final class NameScreen extends Screen {
	private final Screen parent;
	private final ProfileStore store;
	private final String id;
	private final Consumer<String> answer;
	private final String before;
	private EditBox input;
	private Button done;

	/** @param id the profile to rename, or "" for a new one */
	NameScreen(Screen parent, Component question, ProfileStore store, String id, Consumer<String> answer) {
		super(question);
		this.parent = parent;
		this.store = store;
		this.id = id;
		this.answer = answer;
		this.before = id.isEmpty() ? "" : store.active().name();
	}

	@Override
	protected void init() {
		int x = width / 2 - 100;
		boolean first = input == null;
		input = addRenderableWidget(new EditBox(font, x, 80, 200, 20, input, SettingsScreen.text("name")));
		input.setMaxLength(Profile.MAX_NAME_LENGTH);
		if (first) {
			input.setValue(before);
		}
		input.setResponder(typed -> done.active = store.canRename(id, typed));
		done = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> accept())
				.bounds(x, 124, 98, 20).build());
		done.active = store.canRename(id, input.getValue());
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
				.bounds(x + 102, 124, 98, 20).build());
	}

	@Override
	protected void setInitialFocus() {
		setInitialFocus(input);
	}

	private void accept() {
		if (store.canRename(id, input.getValue())) {
			answer.accept(input.getValue());
			onClose();
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (input.isFocused() && event.isConfirmation()) {
			accept();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(font, title, width / 2, 60, SettingsScreen.WHITE);
		if (!done.active && !input.getValue().isBlank()) {
			graphics.centeredText(font, SettingsScreen.text("name.taken"), width / 2, 106, 0xFFFF5555);
		}
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
