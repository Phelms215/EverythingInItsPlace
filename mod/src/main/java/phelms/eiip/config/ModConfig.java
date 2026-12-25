package phelms.eiip.config;

/** Everything in the client's config file. */
public final class ModConfig {
	private final ProfileStore profiles;
	private Display display;

	public ModConfig() {
		this(new ProfileStore(), Display.DEFAULT);
	}

	ModConfig(ProfileStore profiles, Display display) {
		this.profiles = profiles;
		this.display = display;
	}

	public ProfileStore profiles() {
		return profiles;
	}

	public Display display() {
		return display;
	}

	public void setDisplay(Display display) {
		this.display = display;
	}
}
