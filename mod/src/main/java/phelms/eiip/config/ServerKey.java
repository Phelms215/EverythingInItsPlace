package phelms.eiip.config;

import java.util.Locale;

/** The name a server is remembered by (DESIGN.md 4.7). */
public final class ServerKey {
	/** One key for all singleplayer worlds. */
	public static final String SINGLEPLAYER = "singleplayer";

	private static final String DEFAULT_PORT = "25565";

	private ServerKey() {}

	/** An ordinary server: lowercase, without a trailing dot or the default port. */
	public static String of(String address) {
		HostPort parts = split(address);
		return parts.port.isEmpty() || parts.port.equals(DEFAULT_PORT) ? parts.host : parts.host + ":" + parts.port;
	}

	/** A LAN world. Its port changes every time it is opened, so only the host counts. */
	public static String lan(String address) {
		return "lan:" + split(address).host;
	}

	public static String realms(String name) {
		return "realms:" + name.trim();
	}

	private record HostPort(String host, String port) {}

	private static HostPort split(String address) {
		String text = address.trim().toLowerCase(Locale.ROOT);
		int colon = text.lastIndexOf(':');
		// "[::1]:25565" has a port; a bare IPv6 address like "fe80::1" only has colons.
		boolean hasPort = colon >= 0 && (text.startsWith("[") ? text.charAt(colon - 1) == ']' : text.indexOf(':') == colon);
		String host = hasPort ? text.substring(0, colon) : text;
		if (host.endsWith(".")) {
			host = host.substring(0, host.length() - 1);
		}
		return new HostPort(host, hasPort ? text.substring(colon + 1) : "");
	}
}
