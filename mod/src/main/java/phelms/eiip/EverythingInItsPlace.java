package phelms.eiip;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import phelms.eiip.server.ServerConfig;
import phelms.eiip.server.ServerPart;

/** Common entrypoint: runs on dedicated servers and on clients. */
public final class EverythingInItsPlace implements ModInitializer {
	public static final String MOD_ID = "everything-in-its-place";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ServerPart.register(ServerConfig.load(
				FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + "-server.json"), LOGGER::warn));
		LOGGER.info("Everything In Its Place loaded");
	}
}
