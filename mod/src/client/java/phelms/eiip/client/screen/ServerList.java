package phelms.eiip.client.screen;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.network.chat.Component;
import phelms.eiip.client.ProfileSwitcher;
import phelms.eiip.config.Profile;
import phelms.eiip.config.ProfileStore;
import phelms.eiip.config.ServerKey;

/** The remembered servers, each with its profile and a Forget button. */
final class ServerList extends ContainerObjectSelectionList<ServerList.Row> {
	private static final int PROFILE_WIDTH = 110;
	private static final int FORGET_WIDTH = 50;

	ServerList(Minecraft minecraft, ProfileSwitcher profiles, int width, int height, int y, Runnable refresh) {
		super(minecraft, width, height, y, 24);
		ProfileStore store = profiles.store();
		store.servers().forEach((server, id) -> addEntry(new Row(profiles, server, id, refresh)));
	}

	@Override
	public int getRowWidth() {
		return SettingsScreen.WIDTH - 14;
	}

	final class Row extends ContainerObjectSelectionList.Entry<Row> {
		private final String name;
		private final CycleButton<String> profile;
		private final Button forget;

		private Row(ProfileSwitcher profiles, String server, String id, Runnable refresh) {
			ProfileStore store = profiles.store();
			String full = server.equals(ServerKey.SINGLEPLAYER)
					? SettingsScreen.text("servers.singleplayer").getString() : server;
			name = SettingsScreen.clip(minecraft.font, full, getRowWidth() - PROFILE_WIDTH - FORGET_WIDTH - 14);
			profile = CycleButton.<String>builder(p -> Component.literal(
							SettingsScreen.clip(minecraft.font, nameOf(store, p), PROFILE_WIDTH - 8)), id)
					.withValues(store.profiles().stream().map(Profile::id).toList()).displayOnlyValue()
					.create(0, 0, PROFILE_WIDTH, 20, SettingsScreen.text("servers.profile_of", full), (b, p) -> {
						profiles.giveServer(server, p);
						refresh.run();
					});
			forget = Button.builder(SettingsScreen.text("servers.forget"), b -> {
				profiles.change(s -> s.forgetServer(server));
				refresh.run();
			}).size(FORGET_WIDTH, 20).createNarration(m -> SettingsScreen.text("servers.forget.narration", full)).build();
		}

		private static String nameOf(ProfileStore store, String id) {
			return store.profiles().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow().name();
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, boolean hovered) {
			graphics.text(minecraft.font, name, getContentX(), getContentYMiddle() - 4, SettingsScreen.WHITE);
			place(graphics, profile, getContentRight() - FORGET_WIDTH - 2 - PROFILE_WIDTH);
			place(graphics, forget, getContentRight() - FORGET_WIDTH);
		}

		private void place(GuiGraphicsExtractor graphics, AbstractWidget widget, int x) {
			widget.setPosition(x, getContentYMiddle() - 10);
			widget.extractRenderState(graphics);
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return List.of(profile, forget);
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return List.of(profile, forget);
		}
	}
}
